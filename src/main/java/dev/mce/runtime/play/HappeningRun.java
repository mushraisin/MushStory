package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Happening;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryPause;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** A player who is in a large event (D277). */
public final class HappeningRun extends OwnRun<Happening> {
    /** So often it is looked who has come, and the time is kept. */
    private static final int LOOKS = 20, KEEPS = 200;

    private HappeningState state;
    /** The stage whose actions were done for this player, and its round. */
    private int did = -1, round;
    private String last = "";

    HappeningRun(Happening what) {
        super(what);
        state = new HappeningState(what);
    }

    HappeningState state() {
        return state;
    }

    @Override
    protected Object shared() {
        return where + " " + what.name();
    }

    /** Whoever has begun it keeps it. */
    @Override
    protected double claim(ServerPlayer p) {
        return state.level == null ? 2 : 1;
    }

    private void share() {
        if (lead instanceof HappeningRun r) state = r.state;
    }

    private boolean begins(ServerPlayer p) {
        V3 none = new V3(0, 0, 0);
        List<Vec3> at = points(p, List.of(what.at().orElse(none)), what.anchor());
        if (at.isEmpty()) return false;
        state.place = at.getFirst();
        state.level = what.anchor().flatMap(a -> Travel.spot(p, none, what.anchor())).map(Travel.Spot::level).orElse(p.serverLevel());
        return true;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        share();
        if (state.level == null && !begins(p)) return false;
        about(o);
        return true;
    }

    private void about(JsonObject o) {
        o.addProperty("name", what.name());
        state.tell(o);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        share();
        if (state.level == null) return true;
        boolean in = state.near(p, state.here.containsKey(p.getUUID()) ? HappeningState.OUT : 0) && !StoryPause.on(p.getUUID());
        if (in) state.here.put(p.getUUID(), p);
        else state.here.remove(p.getUUID());
        if (lead == null) leads(p);
        Happening.Stage s = state.now();
        if (in && s != null && state.over == 0 && !p.isDeadOrDying() && (did != state.stage || round != state.round)) {
            did = state.stage;
            round = state.round;
            Actions.run(p, s.each(), where);
        }
        if (p.tickCount % 2 == 0 || state.over != 0) news(p);
        return state.over == 0;
    }

    private void leads(ServerPlayer p) {
        boolean kept = state.tick();
        if (state.moved && state.over == 0 && !state.here.isEmpty()) {
            state.moved = false;
            kept = true;
            Actions.run(state.here.values().iterator().next(), state.now().once(), where);
        }
        if (kept || p.tickCount % KEEPS == 0) MceServices.get().progress().own("happening").changed();
        if (what.joins() && p.tickCount % LOOKS == 0 && state.over == 0 && !where.startsWith("mce_try"))
            for (ServerPlayer x : List.copyOf(state.level.players()))
                if (x != p && state.near(x, 0) && MceServices.get().progress().own("happening").of(x.getUUID(), what.name()) == null)
                    MceServices.get().progress().own(x, what, where);
    }

    private void news(ServerPlayer p) {
        JsonObject o = new JsonObject();
        about(o);
        o.addProperty("in", state.here.containsKey(p.getUUID()));
        if (o.toString().equals(last)) return;
        last = o.toString();
        MceNetwork.send(p, new PlayPayloads.Told("happening", true, last));
    }

    @Override
    protected List<Action> over() {
        return state.over > 0 ? what.then() : state.over < 0 ? what.lost() : List.of();
    }

    @Override
    protected void end(ServerPlayer p) {
        state.here.remove(p.getUUID());
        if (alone) state.quiet();
    }

    @Override
    protected void gone() {
        state.here.values().removeIf(x -> x.hasDisconnected() || x.server.getPlayerList().getPlayer(x.getUUID()) != x);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("did", did);
        o.addProperty("didRound", round);
        state.save(o);
    }

    @Override
    protected void load(JsonObject o) {
        did = o.has("did") ? o.get("did").getAsInt() : -1;
        round = o.has("didRound") ? o.get("didRound").getAsInt() : 0;
        state.load(o);
    }

    // --- what the players do ---

    /** All of a player that go on around them now. */
    private static List<HappeningState> of(ServerPlayer p) {
        List<HappeningState> out = new ArrayList<>();
        var part = MceServices.get().progress().own("happening");
        if (part != null) part.each(p.getUUID(), r -> {
            HappeningState s = ((HappeningRun) r).state;
            if (s.here.containsKey(p.getUUID())) out.add(s);
        });
        return out;
    }

    /** @param name of a signal or a thing of a scene; {@code of} is null then */
    public static void did(ServerPlayer p, Deed.Does does, Holder<?> of, String name, double much, boolean named) {
        for (HappeningState s : of(p)) s.did(does, of, name, much, named);
    }

    /** The author goes to the next stage, or to one of them. */
    public static boolean go(ServerPlayer p, int by) {
        List<HappeningState> all = of(p);
        for (HappeningState s : all) s.go(Math.max(0, s.stage + by));
        return !all.isEmpty();
    }
}
