package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Riddle;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Mirrors the player turns. It stays in the world after it is solved, until the story takes it away. */
final class BeamsRun extends OwnRun<Riddle.Beams> {
    private static final int WAIT = 24;
    /** The light goes this high above what the things stand on. */
    private static final double HIGH = 1.25;

    private final List<Double> turns = new ArrayList<>();
    private List<Vec3> mirrors, crystals;
    private Vec3 source;
    private double from, turned;
    private boolean solved;
    /** Ticks since the last crystal shines. */
    private int shines;

    BeamsRun(Riddle.Beams what) {
        super(what);
        what.mirrors().forEach(m -> turns.add(m.turn()));
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (mirrors == null) {
            List<V3> all = new ArrayList<>(List.of(what.from().pos()));
            what.mirrors().forEach(m -> all.add(m.pos()));
            what.crystals().forEach(c -> all.add(c.pos()));
            List<Vec3> at = points(p, all, what.anchor());
            if (at.isEmpty()) return false;
            at = at.stream().map(v -> v.add(0, HIGH, 0)).toList();
            // how the place is turned, seen from two points of it
            List<Vec3> two = points(p, List.of(V3.ZERO, new V3(0, 0, 1)), what.anchor());
            Vec3 d = two.get(1).subtract(two.get(0));
            turned = Math.toDegrees(Math.atan2(-d.x, d.z));
            source = at.get(0);
            mirrors = at.subList(1, 1 + turns.size());
            crystals = at.subList(1 + turns.size(), at.size());
            from = what.from().turn() + turned;
        }
        o.add("source", json(List.of(source)).get(0));
        o.addProperty("yaw", from);
        o.add("places", json(mirrors));
        o.add("ends", json(crystals));
        JsonArray t = new JsonArray();
        turns.forEach(x -> t.add(x + turned));
        o.add("turns", t);
        o.addProperty("done", solved);
        o.addProperty("level", p.level().dimension().location().toString());
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        int i = o.get("mirror").getAsInt();
        if (solved || mirrors.get(i).distanceTo(p.getEyePosition()) > 7) return;
        turns.set(i, (turns.get(i) + (o.has("back") ? -Beam.STEP : Beam.STEP)) % 360);
        p.level()
                .playSound(
                        null,
                        mirrors.get(i).x,
                        mirrors.get(i).y,
                        mirrors.get(i).z,
                        SoundEvents.COPPER_GRATE_PLACE,
                        SoundSource.BLOCKS,
                        0.8f,
                        1.4f);
        told = null;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (solved || mirrors == null || crystals.isEmpty() || p.tickCount % 2 != 0) return true;
        List<Double> now = turns.stream().map(t -> t + turned).toList();
        Beam.Way way = Beam.of(source, from, mirrors, now, crystals, Beam.walls(p.level()));
        shines = way.lit().size() == crystals.size() ? shines + 2 : 0;
        if (shines < WAIT) return true;
        solved = true;
        told = null;
        p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1, 1.3f);
        Actions.run(p, what.solved(), where);
        return true;
    }

    @Override
    protected void save(JsonObject o) {
        JsonArray t = new JsonArray();
        turns.forEach(t::add);
        o.add("turns", t);
        o.addProperty("solved", solved);
    }

    @Override
    protected void load(JsonObject o) {
        JsonArray t = o.getAsJsonArray("turns");
        for (int i = 0; i < turns.size() && i < t.size(); i++)
            turns.set(i, t.get(i).getAsDouble());
        solved = o.get("solved").getAsBoolean();
    }
}
