package dev.mce.client.play;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Streams and winds (D84): seen by what goes with them, and they take the player along. */
final class CurrentView extends PlayView {
    private record Stream(List<Vec3> points, String level, double width, double power, boolean water) {}

    private final Map<String, Stream> all = new HashMap<>();

    @Override
    void on(JsonObject o) {
        all.put(
                name(o),
                new Stream(
                        points(o, "points"),
                        o.get("level").getAsString(),
                        o.has("width") ? o.get("width").getAsDouble() : 3,
                        (o.has("power") ? o.get("power").getAsDouble() : 3) / 20,
                        !o.has("water") || o.get("water").getAsBoolean()));
    }

    private static String name(JsonObject o) {
        return o.has("name") ? o.get("name").getAsString() : "";
    }

    @Override
    void off(JsonObject o) {
        all.remove(name(o));
    }

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        String here = p.level().dimension().location().toString();
        for (Stream s : all.values()) if (s.level.equals(here)) flow(p, s);
    }

    private void flow(LocalPlayer p, Stream s) {
        var random = p.getRandom();
        Vec3 me = p.position().add(0, 0.9, 0), ahead = null;
        double best = s.width;
        for (int i = 1; i < s.points.size(); i++) {
            Vec3 a = s.points.get(i - 1), d = s.points.get(i).subtract(a);
            double t = d.lengthSqr() == 0 ? 0 : Mth.clamp(me.subtract(a).dot(d) / d.lengthSqr(), 0, 1);
            double off = a.add(d.scale(t)).distanceTo(me);
            boolean end = i == s.points.size() - 1 && t >= 1;
            if (off < best && !end) {
                best = off;
                ahead = d.normalize();
            }
            // what goes with it, only near the eyes
            int n = (int) Math.min(6, 1 + d.length() / 6);
            for (int k = 0; k < n; k++) {
                Vec3 at = a.add(d.scale(random.nextDouble()))
                        .add(
                                random.triangle(0, s.width),
                                random.triangle(0, s.width * 0.6),
                                random.triangle(0, s.width));
                if (at.distanceToSqr(me) > 24 * 24) continue;
                boolean wet = p.level().getFluidState(BlockPos.containing(at)).is(FluidTags.WATER);
                if (wet != s.water) continue;
                Vec3 v = d.normalize().scale(s.power * 1.6);
                p.level()
                        .addParticle(wet ? ParticleTypes.BUBBLE : ParticleTypes.CLOUD, at.x, at.y, at.z, v.x, v.y, v.z);
            }
        }
        if (ahead == null || s.water && !p.isInWater() || p.getAbilities().flying || p.isPassenger()) return;
        Vec3 v = p.getDeltaMovement(), to = ahead.scale(s.power);
        double now = v.dot(ahead), more = Math.min(s.power * 0.28, Math.max(0, s.power - now));
        double lift = s.water ? 0 : 0.08 * Math.max(0, ahead.y); // a wind that goes up bears one
        p.setDeltaMovement(
                v.add(to.normalize().scale(more * (1 - 0.6 * best / s.width))).add(0, lift, 0));
    }
}
