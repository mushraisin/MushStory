package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Action;
import dev.mce.data.model.Camp;
import dev.mce.data.model.Hour;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Needs;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The player sits by a fire with others (D104). While the picture is dark, everybody takes their place or goes back. */
final class CampRun extends OwnRun<Camp.Rest> {
    enum Stage {
        /** It gets dark. */
        COMES,
        SITS,
        /** The day goes by until it is night (D177). */
        WAITS,
        SLEEPS,
        /** It gets dark once more, and all go back. */
        LEAVES,
        /** Something woke the player up: they are free, the others and the fire are still there. */
        WOKE
    }

    /** In ticks: until it is dark, how long the night lasts, and the rest of a day. */
    static final int DARK = 12, NIGHT = 130, DAY = 120;
    /** The hour it is dark. */
    private static final double DUSK = 18.75;
    /** So long the camp stays after somebody was woken up and nothing goes on, in ticks, or until they are so far. */
    private static final int STAYS = 400, GONE = 24;
    /** How far from the fire they sit, and how wide apart at most, in degrees. */
    private static final double FAR = 2.35, APART = 44, WIDE = 150;

    private static final class Seat {
        final Camp.Guest guest;
        final NpcEntity npc;
        final Vec3 was, home, at;
        final float turned, turn;
        boolean talked;

        Seat(Camp.Guest guest, NpcEntity npc, Vec3 at, float turn) {
            this.guest = guest;
            this.npc = npc;
            this.at = at;
            this.turn = turn;
            was = npc.position();
            home = npc.home();
            turned = npc.getYRot();
        }
    }

    private final List<Seat> seats = new ArrayList<>();
    private Stage stage = Stage.COMES;
    private int clock;
    private boolean slept, talks;
    /** What still happens this night, the earliest first, and what woke the player up. */
    private final List<Camp.Night> night = new ArrayList<>();

    private Camp.Night woke;
    private Vec3 seat;
    private float turn;
    private final Hearth fire = new Hearth();

    CampRun(Camp.Rest what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("stage", stage.name().toLowerCase(java.util.Locale.ROOT));
        if (woke != null) o.addProperty("woke", true);
        if (stage == Stage.COMES || stage == Stage.WOKE) return true;
        o.add("fire", OwnRun.json(List.of(fire.at)).get(0));
        o.add("seat", OwnRun.json(List.of(seat)).get(0));
        o.addProperty("day", day());
        JsonArray all = new JsonArray();
        for (Seat s : seats) {
            ResourceLocation id = s.guest.npc();
            JsonObject one = new JsonObject();
            one.addProperty("npc", id.toString());
            one.addProperty("entity", s.npc.getId());
            one.addProperty("called", BondRun.called(p.getUUID(), id));
            one.addProperty("sign", BondRun.sign(id));
            double much = BondRun.of(p.getUUID(), id);
            one.addProperty("much", much);
            one.addProperty("step", Needs.ties(id).called(much));
            one.addProperty("talk", s.guest.talk().isPresent());
            one.addProperty("talked", s.talked);
            all.add(one);
        }
        o.add("guests", all);
        return true;
    }

    private void go(Stage to) {
        stage = to;
        clock = 0;
        told = null;
    }

    /** The sun is still up before the night of this camp, so there is something to wait for. In the dark one sleeps. */
    private boolean day() {
        if (!what.daylight() || fire.level == null) return false;
        return sun(Hour.of(fire.level.getDayTime()), what.until(), what.hour());
    }

    /**
     * Whether it is day for a camp.
     *
     * @param now the hour in the world
     * @param until when they wake up there
     * @param night the hour its night begins
     */
    public static boolean sun(double now, double until, double night) {
        double dark = Math.min((night - until + 24) % 24, (DUSK - until + 24) % 24);
        return (now - until + 24) % 24 < dark - 0.05;
    }

    // --- places ---

    private void arrange(ServerPlayer p) {
        var spot = what.pos().or(() -> what.anchor().map(a -> V3.ZERO)).flatMap(v -> Travel.spot(p, v, what.anchor()));
        fire.burn(p, spot);
        ServerLevel level = fire.level;
        Vec3 at = fire.at;
        Vec3 side = p.position().subtract(at).multiply(1, 0, 1);
        if (side.length() < 0.3 || side.length() > 24 || level != p.serverLevel()) side = new Vec3(0, 0, 1);
        side = side.normalize();
        seat = Hearth.floor(level, at.add(side.scale(FAR)));
        turn = Guests.look(seat, at);
        List<Camp.Guest> come = what.people().stream()
                .filter(g -> g.require().isEmpty()
                        || Evaluator.test(
                                g.require().get(), MceServices.get().npcs().context(p)))
                .toList();
        double each = come.size() < 2 ? 0 : Math.min(APART, WIDE / (come.size() - 1));
        for (int i = 0; i < come.size(); i++) {
            double a = Math.toRadians((i - (come.size() - 1) / 2.0) * each);
            Vec3 to = Hearth.floor(level, at.add(side.scale(-FAR).yRot((float) a)));
            Camp.Guest g = come.get(i);
            NpcEntity n = MceServices.get()
                    .npcs()
                    .find(p, g.npc(), 64)
                    .filter(x -> x.level() == level && seats.stream().noneMatch(s -> s.npc == x))
                    .orElseGet(() -> {
                        NpcEntity made = Guests.at(level, g.npc(), to, Guests.look(to, at));
                        made.passing = p.getUUID();
                        return made;
                    });
            seats.add(new Seat(g, n, to, Guests.look(to, at)));
        }
        p.stopRiding();
        p.closeContainer();
        p.teleportTo(level, seat.x, seat.y, seat.z, Set.of(), turn, 0);
        settle(p);
    }

    /** All sit where they belong; a talk may have moved them. */
    private void settle(ServerPlayer p) {
        play(p, "sit", true, 1);
        for (Seat s : seats) {
            MceServices.get().progress().world().leaves(s.npc);
            s.npc.setHome(s.at);
            put(s, s.at, s.turn);
            s.npc.playAnimation(s.guest.doing(), true, 1);
        }
    }

    private static void put(Seat s, Vec3 at, float turn) {
        s.npc.getNavigation().stop();
        s.npc.moveTo(at.x, at.y, at.z, turn, 0);
        s.npc.setYBodyRot(turn);
        s.npc.setYHeadRot(turn);
    }

    private void back() {
        for (Seat s : seats) {
            if (s.npc.isRemoved()) continue;
            if (Guests.is(s.npc)) {
                s.npc.discard();
                continue;
            }
            s.npc.stopAnimation();
            s.npc.setHome(s.home);
            put(s, s.was, s.turned);
        }
        seats.clear();
        fire.out();
    }

    @Override
    protected void save(JsonObject o) {
        if (woke != null) o.addProperty("woke", true);
        fire.save(o);
    }

    @Override
    protected void load(JsonObject o) {
        if (o.has("woke")) stage = Stage.LEAVES;
        fire.load(o);
    }

    // --- time ---

    @Override
    protected boolean tick(ServerPlayer p) {
        clock++;
        if (stage == Stage.COMES) {
            if (clock == 1) fire.left(p);
            if (clock >= DARK) {
                arrange(p);
                go(Stage.SITS);
            }
            return true;
        }
        if (stage == Stage.LEAVES) {
            if (clock == 1) fire.left(p);
            if (clock < DARK) return true;
            if (woke == null || fire.level == null) return false;
            rise(p);
            return true;
        }
        if (stage == Stage.WOKE) {
            if (inTalk(p)) clock = 0;
            return clock < STAYS && p.level() == fire.level && p.position().distanceTo(seat) < GONE;
        }
        boolean talking = inTalk(p);
        if (talks && !talking) settle(p);
        talks = talking;
        if (!talking) hold(p);
        if (stage == Stage.WAITS && clock >= DAY) dusk();
        if (stage != Stage.SLEEPS) return true;
        if (talking) clock--; // somebody speaks in the dream, the night waits
        else happens(p);
        if (stage == Stage.SLEEPS && clock >= NIGHT) wake(p);
        return true;
    }

    private void hold(ServerPlayer p) {
        if (p.position().distanceToSqr(seat) > 0.2)
            p.teleportTo(fire.level, seat.x, seat.y, seat.z, Set.of(), turn, p.getXRot());
        for (Seat s : seats) {
            if (s.npc.position().distanceToSqr(s.at) > 0.1) put(s, s.at, s.turn);
            s.npc.setYBodyRot(s.turn);
        }
        if (p.hurtTime > 0 && stage != Stage.LEAVES) go(Stage.LEAVES);
    }

    /** So many hours after the player came. */
    private double after(double hour) {
        return (hour - what.hour() + 24) % 24;
    }

    /** What happens this night is known when they fall asleep. */
    private void sleeps(ServerPlayer p) {
        var facts = MceServices.get().npcs().context(p);
        night.clear();
        for (Camp.Night n : what.night())
            if (after(n.hour()) <= after(what.until())
                    && p.getRandom().nextInt(100) < n.chance()
                    && (n.require().isEmpty() || Evaluator.test(n.require().get(), facts))) night.add(n);
        night.sort(java.util.Comparator.comparingDouble(n -> after(n.hour())));
        go(Stage.SLEEPS);
    }

    /** Everybody stands up, and what has woken the player goes on. */
    private void rise(ServerPlayer p) {
        still(p);
        for (Seat s : seats) if (!s.npc.isRemoved()) s.npc.stopAnimation();
        go(Stage.WOKE);
        Actions.run(p, woke.actions(), where);
    }

    private void happens(ServerPlayer p) {
        double now = after(what.until()) * Sky.smooth(clock / (double) NIGHT);
        while (!night.isEmpty() && after(night.getFirst().hour()) <= now) {
            Camp.Night n = night.removeFirst();
            if (!n.wakes()) {
                Actions.run(p, n.actions(), where);
                continue;
            }
            woke = n;
            Sky.set(fire.level, Sky.next(fire.level.getDayTime(), n.hour()));
            go(Stage.LEAVES);
            return;
        }
    }

    /** The night has come, and they still sit here. */
    private void dusk() {
        Sky.set(fire.level, Sky.next(fire.level.getDayTime(), what.hour()));
        Sky.settle(fire.level);
        go(Stage.SITS);
    }

    private void wake(ServerPlayer p) {
        slept = true;
        Sky.set(fire.level, Sky.next(fire.level.getDayTime(), what.until()));
        Sky.settle(fire.level);
        if (MceServices.get().progress().own("wounds").of(p.getUUID(), "") instanceof WoundsRun r) r.onSlept(p);
        p.heal(p.getMaxHealth() / 2);
        p.resetStat(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST));
        GrowDeeds.did(p, dev.mce.data.model.Deed.Does.SLEEP, null, 1);
        go(Stage.LEAVES);
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (stage != Stage.SITS || inTalk(p)) return;
        if (o.has("talk")) {
            Seat s = seats.get(o.get("talk").getAsInt());
            if (s.guest.talk().isEmpty()) return;
            s.talked = true;
            told = null;
            MceServices.get().dialogues().start(p, s.guest.talk().get());
        } else if (o.has("wait") && day()) go(Stage.WAITS);
        else if (o.has("sleep") && what.sleep() && !day()) sleeps(p);
        else if (o.has("up")) go(Stage.LEAVES);
    }

    @Override
    protected void end(ServerPlayer p) {
        if (seat != null) still(p);
        back();
    }

    @Override
    protected void gone() {
        back();
        stage = Stage.COMES;
        clock = 0;
        woke = null;
    }

    @Override
    protected List<Action> over() {
        List<Action> all = new ArrayList<>(slept ? what.slept() : List.of());
        all.addAll(what.then());
        return all;
    }
}
