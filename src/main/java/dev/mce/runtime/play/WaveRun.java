package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Terrain;
import dev.mce.runtime.story.Travel;
import dev.mce.runtime.terrain.Flying;
import dev.mce.runtime.terrain.Surface;
import dev.mce.runtime.terrain.WaveLand;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A wave runs through the ground (D280). The clients draw it; here it throws whoever stands there and leaves other ground. */
final class WaveRun extends OwnRun<Terrain.Wave> {
    private final Set<Long> thrown = new HashSet<>();
    private WaveLand land;
    private int age;
    private Vec3 middle;
    private ServerLevel level;

    WaveRun(Terrain.Wave what) {
        super(what);
    }

    private boolean place(ServerPlayer p) {
        if (middle != null) return true;
        List<Vec3> at = points(p, List.of(what.at()), what.anchor());
        if (at.isEmpty()) return false;
        middle = at.getFirst();
        level = Travel.spot(p, what.at(), what.anchor()).map(s -> s.level()).orElse(p.serverLevel());
        return true;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (!first || age > 0 || !place(p)) return true; // after a new login the rest of it is not seen
        JsonArray m = new JsonArray();
        for (double v : new double[] {middle.x, middle.y, middle.z}) m.add(v);
        JsonObject seen = o.deepCopy();
        seen.add("middle", m);
        Flying.near(level, middle, "land_wave", seen);
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (!place(p)) return false;
        if (land == null)
            land = new WaveLand(level, what, middle, (at, s) -> MceServices.get().progress().world().change(level, at, where, () -> level.setBlock(at, s, WaveLand.QUIET)));
        age++;
        for (int i = 0; i < what.times(); i++) {
            double front = what.front(i, age);
            if (i == 0) land.until(front);
            if (what.throwing() || what.harm() > 0) meets(i, front);
        }
        return age < what.lasts();
    }

    // --- whom it meets ---

    private void meets(int wave, double front) {
        if (front < 0 || front > what.radius() + Terrain.Wave.WIDE) return;
        double r = Math.min(front, what.radius()) + 1;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, 2 * r, 2 * Surface.REACH, 2 * r), LivingEntity::onGround)) {
            double x = e.getX() - middle.x, z = e.getZ() - middle.z, far = Math.hypot(x, z), up = what.lift(front, far);
            if (up <= 0.15 || e.isSpectator() || !thrown.add((long) e.getId() << 4 | wave)) continue;
            double high = what.height() * (1 - 0.6 * far / what.radius());
            if (what.throwing() && high > 0.2) {
                double out = (what.inward() ? -0.25 : 0.25) * Math.min(1.5, high), l = Math.max(0.1, far);
                e.push(x / l * out, 0.25 + 0.22 * high, z / l * out);
                e.hurtMarked = true;
            }
            if (what.harm() > 0) e.hurt(level.damageSources().generic(), (float) what.harm());
        }
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("age", age);
    }

    @Override
    protected void load(JsonObject o) {
        if (o.has("age")) age = o.get("age").getAsInt();
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void end(ServerPlayer p) {
        if (land != null) land.rest();
    }
}
