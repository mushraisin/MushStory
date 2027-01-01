package dev.mce.runtime.dialogue;

import dev.mce.MceServices;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Cue;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.Deed;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.play.SkipRun;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Travel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Those who take part in a talk do what the author wrote between and inside the lines (D147). */
final class Acting {
    /** Who hears the one who speaks, and for how many ticks a player may be gone before all go their ways. */
    private static final double HEARS = 9, SEES = 24;

    private static final int GONE = 1200, LONGEST = 6000;

    /** For the camera of the talk. */
    interface Shots {
        void show(Enums.TalkView view, String about);

        /** What the line has waited for at this remark is done. */
        default void goOn(int mark) {}
    }

    private final Supplier<Optional<ServerPlayer>> online;
    private final DialogueDef def;
    private final String where;
    private final Shots shots;
    private final Map<ResourceLocation, ActBody> bodies = new LinkedHashMap<>();
    private final ActSearch search = new ActSearch(this::player);
    private final ActGifts given = new ActGifts(this);
    private final Hands hands;
    private final ActLate late = new ActLate();

    private ResourceLocation speaker;
    private String to = Cue.PLAYER;
    private DialogueNode at;
    private List<Cue> cues = List.of();
    /** How many remarks are done, and how many the words have come to. */
    private int done, due;

    private int waited, onWay;
    /** What comes next waits for this one. */
    private Cue holds;

    private boolean begun, asked, over, said;
    /** The player says this line. */
    private boolean mine;

    /** They talk with somebody else: whoever is needed there may go there. */
    boolean aside;

    private Vec3 from;
    private int seen, age;

    Acting(ResourceLocation id, DialogueDef def, Supplier<Optional<ServerPlayer>> online, Shots shots) {
        this.where = "dialogue " + id;
        this.def = def;
        this.online = online;
        this.shots = shots;
        this.hands = new Hands(def.settings().hands());
    }

    // --- lines ---

    void line(DialogueNode.Line l) {
        asked = false;
        if (l == at && !said) { // it is only shown again
            for (int i = 0; i < done; i++) if (cues.get(i).holds() && cues.get(i) != holds) shots.goOn(i);
            return;
        }
        begins(l, l.acts());
        mine = l.speaker().filter(DialogueNode.HERO::equals).isPresent();
        speaker = mine ? null : l.speaker().orElse(null);
        to = l.to().orElse(Cue.PLAYER);
        ActBody b = speaker == null ? null : body(speaker);
        acted((int) cues.stream().filter(c -> c.at() == 0).count());
        if (mine)
            player().ifPresent(p ->
                    l.anim().ifPresent(a -> MceServices.get().animations().play(p, a, false, 1)));
        if (b == null) return;
        l.anim().ifPresent(a -> b.move(a, Mood.NEUTRAL));
        boolean told = l.anim().isPresent()
                || l.acts().stream()
                        .anyMatch(c -> c.who().isEmpty() && (c.act() == Cue.Act.MOVE || c.act() == Cue.Act.POSE));
        if (!told && b.npc.def().map(NpcDef::model).orElse(null) instanceof NpcDef.PlayerModel)
            hands.of(speaker, l, b.poses()).ifPresent(a -> b.move(a, Mood.NEUTRAL));
    }

    private void begins(DialogueNode node, List<Cue> what) {
        at = node;
        cues = what;
        done = due = waited = 0;
        holds = null;
        begun = said = false;
    }

    /** So many remarks of the line have come. */
    void acted(int count) {
        due = Math.max(due, Math.min(count, cues.size()));
        flow();
    }

    /** One after another, and none before that which is waited for is done; true while it is not. */
    private boolean flow() {
        while (true) {
            if (holds != null) {
                if (busy(holds) && ++waited < LONGEST) return true;
                holds = null;
                shots.goOn(done - 1);
            }
            if (done >= due) return false;
            Cue c = cues.get(done++);
            apply(c);
            waited = 0;
            if (c.holds()) holds = c;
        }
    }

    /** They are still at what this remark tells them. */
    private boolean busy(Cue c) {
        if (late.waits(c, player().orElse(null))) return true;
        return who(c).map(bodies::get)
                .filter(b -> !b.npc.isRemoved() && b.led() && (b.legs.busy() || given.busy(b)))
                .isPresent();
    }

    /** Somebody is still on the way the last line sent them, and the next one is to come after that. */
    boolean going() {
        return ++onWay <= LONGEST && flow();
    }

    /** The line is over, also when it was not read to its end. */
    void said() {
        onWay = 0;
        if (at instanceof DialogueNode.Line) acted(cues.size());
        said = true;
    }

    /** The player is asked something: all wait for what they say. */
    void asks() {
        asked = true;
        to = Cue.PLAYER;
    }

    // --- without words ---

    void mime(DialogueNode.Mime m) {
        asked = mine = false;
        begins(m, m.acts());
    }

    /** Goes on with the remarks of a node without words; how many ticks until it is worth asking again, or 0. */
    int mimes() {
        for (; done < cues.size(); done++, begun = false) {
            Cue c = cues.get(done);
            if (!begun) {
                apply(c);
                waited = 0;
            }
            int left = waits(c, !begun);
            begun = true;
            if (left > 0 && waited < LONGEST) {
                waited += left;
                return left;
            }
        }
        return 0;
    }

    private int waits(Cue c, boolean first) {
        if (c.holds() && (late.waits(c, player().orElse(null)) || who(c).map(bodies::get).isPresent())) return busy(c) ? 1 : 0;
        if (c.meanwhile()) return 0;
        return switch (c.act()) {
            case WAIT -> first ? c.pause() : 0;
            case GIVE, TAKE -> first ? ActGifts.HANDS * 2 : 0; // the player does it
            case DO -> player().filter(p -> SkipRun.on(p.getUUID())).isPresent() ? 1 : 0;
            case MOVE -> {
                AnimDef a = c.anim().map(ActBody::def).orElse(null);
                yield first && a != null && !a.loop() ? Math.max(1, a.length() - 6) : 0;
            }
            // the next remark begins when they stand or sit there
            case POSE -> {
                // one that leans on something goes there first
                if (who(c).map(bodies::get)
                        .filter(b -> b.legs.leans() && b.legs.busy())
                        .isPresent()) yield 1;
                yield first ? c.anim().map(ActBody::def).map(AnimDef::into).orElse(0) : 0;
            }
            default -> 0;
        };
    }

    // --- remarks ---

    private Optional<ResourceLocation> who(Cue c) {
        return c.who().isEmpty() ? Optional.ofNullable(speaker) : c.who().map(ResourceLocation::tryParse);
    }

    private void apply(Cue c) {
        if (c.act() == Cue.Act.VIEW) shots.show(c.view(), c.who().orElse(speaker == null ? "" : speaker.toString()));
        if (c.act() == Cue.Act.DO) player().ifPresent(p -> Actions.run(p, c.does(), where + " " + at.id()));
        if (!c.act().body()) return;
        if (c.who().map(Cue.PLAYER::equals).orElse(mine)) {
            player().ifPresent(p -> mine(p, c));
            return;
        }
        who(c).ifPresent(id -> {
            if (c.act() == Cue.Act.COME) comes(id, c);
            ActBody b = body(id);
            if (b != null) acts(b, c);
            else if (look(id, false) == null) late.add(id, c, age);
        });
    }

    /** False when they are still not found. */
    private boolean comesUp(ResourceLocation id, Cue c) {
        ActBody b = body(id);
        if (b != null) acts(b, c);
        return b != null || look(id, false) != null;
    }

    /** What the body of the player shows. */
    private void mine(ServerPlayer p, Cue c) {
        var anims = MceServices.get().animations();
        if (c.act() == Cue.Act.MOVE) c.anim().ifPresent(a -> anims.play(p, a, false, 1));
        if (c.act() == Cue.Act.POSE)
            anims.play(
                    p,
                    c.anim().orElse(dev.mce.runtime.anim.AnimationService.NONE),
                    c.anim().isPresent(),
                    1);
        given.mine(p, c);
    }

    private void acts(ActBody b, Cue c) {
        switch (c.act()) {
            case LOOK -> b.look(c);
            case POSE -> b.pose(c.anim());
            case MOVE -> c.anim().ifPresent(a -> b.move(a, Mood.NEUTRAL));
            case FACE -> b.face(c);
            case HOLD -> b.hold(c.item());
            case GO, USE, FOLLOW, LEAVE -> {
                if (b.legs.busy() && follows(c)) b.legs.then(c);
                else b.up().begin(c);
            }
            case FREE -> b.up().free();
            case TAKE, GIVE -> {
                if (b.legs.busy()) b.legs.then(c);
                else if (b.legs.apart(c)) b.up().begin(c); // hands it over when it is there
                else hands(b, c);
            }
            default -> {}
        }
    }

    private void hands(ActBody b, Cue c) {
        if (c.act() == Cue.Act.TAKE) given.take(b, c);
        else given.give(b, c);
    }

    /** Whoever had to come nearer first is there. */
    void hands(NpcEntity npc, Cue c) {
        npc.npcId().map(bodies::get).ifPresent(b -> hands(b, c));
    }

    void after(NpcEntity npc, Deed d) {
        npc.npcId().map(bodies::get).ifPresent(b -> b.after(d));
    }

    /** Whether it is the next part of a way: at the same word, or without words after one nobody waits for. */
    private boolean follows(Cue c) {
        Cue was = null;
        for (Cue x : cues) {
            if (x == c) break;
            if ((x.act() == Cue.Act.GO || x.act() == Cue.Act.USE) && who(x).equals(who(c))) was = x;
        }
        return was != null && was.meanwhile();
    }

    private void comes(ResourceLocation id, Cue c) {
        ServerPlayer p = player().orElse(null);
        if (p == null) return;
        NpcEntity there = look(id, true);
        boolean aimed = c.pos().isPresent() || c.anchor().isPresent();
        if (there != null && !aimed) return;
        Vec3 pos = aimed ? place(null, c) : Guests.place(p, 5, 140);
        if (pos == null) return;
        if (there != null) there.teleportTo(pos.x, pos.y, pos.z);
        else NpcPlaces.put(p, id, "move", pos.x + " " + pos.y + " " + pos.z);
        search.forget(id);
    }

    // --- who is there ---

    boolean alive(int now) { return !over && now - seen < GONE; }

    Optional<ServerPlayer> player() { return online.get(); }

    String where() {
        return where;
    }

    /** Has things of its own to do and goes on with them. */
    boolean busy(NpcEntity npc) {
        if (!def.settings().alive() || def.settings().meanwhile() == Enums.Meanwhile.STAY) return false;
        return npc.companion() || npc.def().filter(NpcDef::busy).isPresent();
    }

    boolean speaks(NpcEntity npc) {
        return speaker != null && npc.npcId().filter(speaker::equals).isPresent();
    }

    /** Takes part in this talk. */
    boolean has(NpcEntity npc) {
        ActBody b = npc.npcId().map(bodies::get).orElse(null);
        return b != null && b.npc == npc && b.led();
    }

    /** Who spoke last; null when they are not near. */
    NpcEntity speaker() {
        return speaker == null ? null : look(speaker, false);
    }

    /** Whom one attends to while there is no remark about it. */
    LivingEntity heeds(NpcEntity npc) {
        LivingEntity p = player().filter(x -> x.level() == npc.level()).orElse(null);
        if (asked || mine) return p != null && npc.distanceTo(p) < HEARS ? p : null;
        LivingEntity says = speaker == null ? null : look(speaker, false);
        LivingEntity whom = speaks(npc) ? somebody(to) : says;
        double far = whom == p ? SEES : HEARS;
        return whom == null || whom == npc || npc.distanceTo(whom) > far ? null : whom;
    }

    /** The player or a character by its id; null when there is nobody near. */
    LivingEntity somebody(String name) {
        if (name.equals(Cue.PLAYER)) return player().orElse(null);
        ResourceLocation id = ResourceLocation.tryParse(name);
        return id == null ? null : look(id, false);
    }

    /** For whom one sets out: near the player first, else near the one who goes. */
    LivingEntity somebody(String name, NpcEntity from) {
        LivingEntity near = somebody(name);
        return near != null || name.equals(Cue.PLAYER) ? near : ActSearch.near(from, name);
    }

    private NpcEntity look(ResourceLocation id, boolean now) {
        return search.look(id, now, age);
    }

    /** To tell a character something; null when it is not near or somebody else tells it what to do. */
    ActBody body(ResourceLocation id) {
        ActBody b = bodies.get(id);
        if (b != null && !b.npc.isRemoved() && b.npc.directed == b) return b;
        NpcEntity n = look(id, true);
        if (n == null || n.sceneActor() || n.pair().isPresent()) return null;
        if (n.directed instanceof ActBody other && other.led()) return null;
        b = new ActBody(n, this);
        bodies.put(id, b);
        if (def.settings().alive() && def.settings().meanwhile() == Enums.Meanwhile.FOLLOW) b.legs.follow(Cue.PLAYER);
        return b;
    }

    /** On which side of the player one walks. */
    int side(NpcEntity npc) {
        int i = 0;
        for (ActBody b : bodies.values()) {
            if (b.npc == npc) break;
            i++;
        }
        return i % 2 == 0 ? 1 : -1;
    }

    /** In the space of the anchor, else counted from where the player was when the talk began. */
    Vec3 place(NpcEntity npc, Cue c) {
        ServerPlayer p = player().orElse(null);
        if (p == null) return null;
        V3 at = c.pos().orElse(new V3(0, 0, 0));
        if (c.anchor().isEmpty()) return from.add(at.x(), at.y(), at.z());
        return Travel.spot(p, at, c.anchor())
                .filter(s -> npc == null || s.level() == npc.level())
                .map(Travel.Spot::pos)
                .orElse(null);
    }

    // --- time ---

    void tick() {
        ServerPlayer p = player().orElse(null);
        if (over || p == null) return;
        if (from == null || SkipRun.on(p.getUUID())) from = p.position();
        age = p.server.getTickCount();
        seen = age;
        given.tick();
        if (age % 5 == 0) late.tick(age, p, this::comesUp);
        if (at instanceof DialogueNode.Line) flow();
        // those who are named take part from the beginning, or as soon as they are near
        if (age % 20 == 0) def.participants().forEach(this::body);
    }

    void begin(ServerPlayer p) {
        from = p.position();
        age = p.server.getTickCount();
        seen = age;
        def.participants().forEach(this::body);
    }

    void end() {
        over = true;
        given.end();
        bodies.values().forEach(ActBody::release);
        bodies.clear();
    }
}
