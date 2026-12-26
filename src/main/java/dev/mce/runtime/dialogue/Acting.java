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
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.play.SkipRun;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Inventories;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Those who take part in a talk do what the author wrote between and inside the lines (D147). */
final class Acting {
    /** Who hears the one who speaks, and for how many ticks a player may be gone before all go their ways. */
    private static final double HEARS = 9, SEES = 24;

    private static final int GONE = 1200, HANDS = 9, LONGEST = 1200;

    /** For the camera of the talk. */
    interface Shots {
        void show(Enums.TalkView view, String about);
    }

    private record Later(int[] left, Runnable what) {}

    private final Supplier<Optional<ServerPlayer>> online;
    private final DialogueDef def;
    private final String where;
    private final Shots shots;
    private final Map<ResourceLocation, ActBody> bodies = new LinkedHashMap<>();
    private final Map<ResourceLocation, NpcEntity> found = new HashMap<>();
    private final Map<ResourceLocation, Integer> sought = new HashMap<>();
    private final List<Later> later = new ArrayList<>();
    private final Hands hands;

    private ResourceLocation speaker;
    private String to = Cue.PLAYER;
    private DialogueNode at;
    private List<Cue> cues = List.of();
    private int done, waited;
    private boolean begun, asked, over;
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
        if (l == at) return; // it is only shown again
        begins(l, l.acts());
        mine = l.speaker().filter(DialogueNode.HERO::equals).isPresent();
        speaker = mine ? null : l.speaker().orElse(null);
        to = l.to().orElse(Cue.PLAYER);
        ActBody b = speaker == null ? null : body(speaker);
        acted((int) cues.stream().filter(c -> c.at() == 0).count());
        if (mine) player().ifPresent(p -> l.anim().ifPresent(a -> MceServices.get().animations().play(p, a, false, 1)));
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
        done = 0;
        begun = false;
    }

    /** So many remarks of the line have come. */
    void acted(int count) {
        while (done < Math.min(count, cues.size())) apply(cues.get(done++));
    }

    /** The line is over, also when it was not read to its end. */
    void said() {
        if (at instanceof DialogueNode.Line) acted(cues.size());
        at = null;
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
        if (c.meanwhile()) return 0;
        return switch (c.act()) {
            case WAIT -> first ? c.pause() : 0;
            case GO, USE, LEAVE -> who(c).map(bodies::get)
                            .filter(b -> !b.npc.isRemoved() && b.legs.busy())
                            .isPresent()
                    ? 1
                    : 0;
            case GIVE -> first ? HANDS * 2 : 0;
            case DO -> player().filter(p -> SkipRun.on(p.getUUID())).isPresent() ? 1 : 0;
            case MOVE -> {
                AnimDef a = c.anim().map(ActBody::def).orElse(null);
                yield first && a != null && !a.loop() ? Math.max(1, a.length() - 6) : 0;
            }
            // the next remark begins when they stand or sit there
            case POSE -> {
                // one that leans on something goes there first
                if (who(c).map(bodies::get).filter(b -> b.legs.leans() && b.legs.busy()).isPresent()) yield 1;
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
        });
    }

    /** What the body of the player shows. */
    private void mine(ServerPlayer p, Cue c) {
        var anims = MceServices.get().animations();
        if (c.act() == Cue.Act.MOVE) c.anim().ifPresent(a -> anims.play(p, a, false, 1));
        if (c.act() == Cue.Act.POSE)
            anims.play(p, c.anim().orElse(dev.mce.runtime.anim.AnimationService.NONE), c.anim().isPresent(), 1);
        if (c.act() != Cue.Act.GIVE) return;
        c.item().ifPresent(i -> Inventories.give(p, i, 1, true));
        hands(c, c.item());
    }

    private void acts(ActBody b, Cue c) {
        switch (c.act()) {
            case LOOK -> b.look(c);
            case POSE -> b.pose(c.anim());
            case MOVE -> c.anim().ifPresent(a -> b.move(a, Mood.NEUTRAL));
            case FACE -> b.face(c.mood());
            case HOLD -> b.hold(c.item());
            case GO -> b.up().go(c);
            case USE -> b.up().use(c);
            case FOLLOW -> b.up().follow(c);
            case FREE -> b.up().free();
            case LEAVE -> {
                if (c.pos().isPresent() || c.anchor().isPresent()) b.up().go(c);
                else b.legs.vanish();
            }
            case GIVE -> {
                if (c.item().isPresent()) b.hold(c.item());
                var what = c.item().or(() -> Optional.of(BuiltInRegistries.ITEM.getKey(b.npc.getMainHandItem().getItem())));
                b.move(ResourceLocation.fromNamespaceAndPath("mce", "give"), Mood.NEUTRAL);
                later.add(new Later(new int[] {HANDS}, () -> {
                    b.keep(ItemStack.EMPTY);
                    hands(c, what);
                }));
            }
            default -> {}
        }
    }

    /** It is in the hands of the other one now. */
    private void hands(Cue c, Optional<ResourceLocation> item) {
        String name = c.to().orElse(Cue.PLAYER);
        if (name.equals(Cue.PLAYER)) player().ifPresent(p -> item.ifPresent(i -> Inventories.give(p, i, 1, false)));
        else {
            ActBody b = Optional.ofNullable(ResourceLocation.tryParse(name)).map(this::body).orElse(null);
            if (b != null) b.keep(ActBody.stack(item));
        }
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
        found.remove(id);
        sought.remove(id);
    }

    // --- who is there ---

    boolean alive(int now) {
        return !over && now - seen < GONE;
    }

    Optional<ServerPlayer> player() {
        return online.get();
    }

    String where() {
        return where;
    }

    /** Has things of its own to do and goes on with them. */
    boolean busy(NpcEntity npc) {
        if (!def.settings().alive() || def.settings().meanwhile() == Enums.Meanwhile.STAY) return false;
        return npc.companion()
                || npc.def()
                        .filter(d -> !d.day().isEmpty() || d.patrol().isPresent())
                        .isPresent();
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

    private NpcEntity look(ResourceLocation id, boolean now) {
        NpcEntity n = found.get(id);
        if (n != null && !n.isRemoved()) return n;
        Integer last = sought.get(id);
        if (!now && last != null && age - last < 10) return null;
        sought.put(id, age);
        n = player().flatMap(p -> MceServices.get().npcs().speaker(p, id)).orElse(null);
        found.put(id, n);
        return n;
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
        if (def.settings().alive() && def.settings().meanwhile() == Enums.Meanwhile.FOLLOW)
            b.legs.follow(Cue.PLAYER);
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
        for (int i = 0; i < later.size(); i++)
            if (--later.get(i).left[0] <= 0) later.remove(i--).what.run();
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
        List<Later> rest = List.copyOf(later);
        later.clear();
        rest.forEach(l -> l.what.run());
        bodies.values().forEach(ActBody::release);
        bodies.clear();
    }
}
