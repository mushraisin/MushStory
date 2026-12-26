package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Journey;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.npc.Stands;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** It gets dark, everybody is somewhere else, it gets light (D169). */
public final class SkipRun extends OwnRun<Journey.Skip> {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Skip");
    /** Those who stand as near as this come along. */
    private static final double ALONG = 24;
    /** The client has to load the place; it does not take longer than this. */
    private static final int LONGEST = 300;

    private static final int HOURS = 24000 * 3;

    private enum Now {
        CLOSING,
        DARK,
        LIGHT
    }

    private Now now = Now.CLOSING;
    private int age;
    /** Which of those beside the one who leads this is; -1: it is the one who leads. */
    private int beside = -1;

    private boolean lit;
    private List<Reach.Spot> needs;

    SkipRun(Journey.Skip what) {
        super(what);
    }

    /** It is dark around the player, or gets dark. */
    public static boolean on(UUID player) {
        return MceServices.get().progress().own("skip").of(player, "") != null;
    }

    private static boolean watches(ServerPlayer p) {
        return MceServices.get().scenes().watching(p.getUUID()).isPresent();
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (now == Now.CLOSING && watches(p)) return false; // the scene first
        o.addProperty("now", now.ordinal());
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (told == null || p.isDeadOrDying()) return true;
        age++;
        p.invulnerableTime = Math.max(p.invulnerableTime, 20);
        switch (now) {
            case CLOSING -> {
                if (age == 1 && what.all()) others(p);
                boolean ready = ready(p); // begins to load at once
                if (age < ticks(what.fade()) || !ready) return true;
                go(p);
                next(Now.DARK);
            }
            case DARK -> {
                if (age >= ticks(what.lasts())) next(Now.LIGHT);
            }
            case LIGHT -> {
                return !lit && age < LONGEST;
            }
        }
        return true;
    }

    /** Where they come from and where they go to is loaded; it stays dark until then. */
    private boolean ready(ServerPlayer p) {
        if (needs == null) {
            needs = new ArrayList<>();
            what.with().forEach(s -> needs.addAll(Stands.needs(p, s)));
            if (what.elsewhere())
                Travel.spot(p, what.pos().orElse(V3.ZERO), what.anchor())
                        .ifPresent(s -> needs.add(new Reach.Spot(s.level(), s.pos())));
        }
        if (age % 40 <= 1) needs.forEach(s -> Reach.hold(s.level(), s.at()));
        return age > LONGEST || needs.stream().allMatch(s -> Reach.there(s.level(), s.at()));
    }

    private void next(Now to) {
        now = to;
        age = 0;
        told = null; // the client hears of it
        MceServices.get().progress().own("skip").changed();
    }

    private static int ticks(double seconds) {
        return (int) Math.round(seconds * 20);
    }

    private void others(ServerPlayer p) {
        int n = what.with().size();
        for (ServerPlayer x : List.copyOf(p.serverLevel().players())) {
            if (x == p || x.isSpectator() || x.isDeadOrDying() || x.distanceTo(p) > ALONG) continue;
            if (watches(x) || on(x.getUUID())) continue;
            MceServices.get().progress().own(x, what.along(), where);
            if (MceServices.get().progress().own("skip").of(x.getUUID(), "") instanceof SkipRun r) r.beside = n++;
        }
    }

    /** What nobody sees. */
    private void go(ServerPlayer p) {
        if (what.elsewhere()) {
            p.stopRiding();
            Optional<V3> turn = what.turn().map(t -> new V3(0, t, 0));
            if (!Travel.go(p, what.pos().orElse(V3.ZERO), turn, what.anchor()))
                LOGGER.warn("Place {} is not set in this world; {}", what.anchor().orElse(""), where);
            if (what.anchor().isEmpty()) {
                Vec3 on = Stands.floor(p.serverLevel(), p.position());
                p.teleportTo(on.x, on.y, on.z);
            }
            if (beside >= 0) {
                Vec3 to = Stands.beside(p.serverLevel(), p.position(), p.getYRot(), beside + 1)
                        .get(beside)
                        .at();
                p.teleportTo(to.x, to.y, to.z);
            }
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            p.fallDistance = 0;
        }
        ServerLevel level = p.serverLevel();
        what.weather().ifPresent(w -> weather(level, w));
        what.hour().ifPresent(h -> {
            Sky.set(level, Sky.next(level.getDayTime(), h));
            Sky.settle(level);
        });
        fellows(p);
        Actions.run(p, what.does(), where);
    }

    private void fellows(ServerPlayer p) {
        var free = Stands.beside(
                        p.serverLevel(), p.position(), p.getYRot(), what.with().size())
                .iterator();
        for (Journey.Stand s : what.with()) {
            if (s.how() == Journey.How.AWAY) {
                Stands.away(p, s.npc(), where, false);
                continue;
            }
            Optional<Stands.Place> own = s.placed() ? Stands.place(p, s) : Optional.empty();
            Stands.put(p, s, own.orElseGet(free::next), where, false);
        }
    }

    private static void weather(ServerLevel level, Enums.Weather w) {
        switch (w) {
            case CLEAR -> level.setWeatherParameters(HOURS, 0, false, false);
            case RAIN -> level.setWeatherParameters(0, HOURS, true, false);
            case THUNDER -> level.setWeatherParameters(0, HOURS, true, true);
        }
    }

    /** The client begins to show the world again. */
    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (now == Now.LIGHT && o.has("light")) lit = true;
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("now", now.ordinal());
        o.addProperty("age", age);
        o.addProperty("beside", beside);
    }

    @Override
    protected void load(JsonObject o) {
        now = Now.values()[o.get("now").getAsInt()];
        age = o.get("age").getAsInt();
        beside = o.get("beside").getAsInt();
    }
}
