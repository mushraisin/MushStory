package dev.mce.runtime.power;

import com.google.gson.JsonObject;
import dev.mce.data.model.Power;
import dev.mce.runtime.terrain.Surface;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Rays of light (D282): where the foot goes, and whom they meet. */
final class Rays {
    /** Ticks between two blows, and between two words about where the foot is. */
    private static final int BLOWS = 10, WORDS = 2;

    private Rays() {}

    static void tick(ServerLevel level, OpenPower o, Power.Ray r) {
        if (!o.works()) return;
        if (r.goes()) {
            goes(level, o, r);
            if (o.age % WORDS == 0) {
                JsonObject j = new JsonObject();
                j.addProperty("id", o.id);
                j.add("to", OpenPower.vec(o.foot));
                Powers.send(o, j);
            }
        }
        AABB room = new AABB(o.from, o.foot).inflate(r.width());
        for (ServerPlayer p : level.players()) {
            boolean in = p.isAlive() && !p.isSpectator() && in(o, r, p);
            if (in && r.lifts()) Floating.soft(p);
            Powers.meets(o, p, in, r.hit());
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, room, e -> !e.isSpectator() && in(o, r, e))) {
            if (r.harm() > 0 && (o.age + e.getId()) % BLOWS == 0) e.hurt(level.damageSources().magic(), (float) (r.harm() * BLOWS / 20));
            if (!r.lifts() || e instanceof ServerPlayer || e instanceof dev.mce.runtime.npc.NpcEntity) continue;
            Vec3 v = e.getDeltaMovement(), to = o.from.subtract(o.foot).normalize().scale(0.16);
            e.setDeltaMovement(v.scale(0.8).add(to.scale(0.2)).add(0, 0.08, 0));
            e.resetFallDistance();
            e.hurtMarked = true;
        }
    }

    static boolean in(OpenPower o, Power.Ray r, LivingEntity e) {
        Vec3 way = o.foot.subtract(o.from), me = e.getBoundingBox().getCenter();
        double t = Math.clamp(me.subtract(o.from).dot(way) / Math.max(1e-6, way.lengthSqr()), 0, 1);
        Vec3 near = o.from.add(way.scale(t)).subtract(me);
        double half = r.width() / 2 + 0.2;
        return near.horizontalDistance() < half + e.getBbWidth() / 2 && Math.abs(near.y) < half + e.getBbHeight() / 2
                && near.length() < half + Math.max(e.getBbWidth(), e.getBbHeight()) / 2;
    }

    /** Round its place, or after somebody; always on the ground. */
    private static void goes(ServerLevel level, OpenPower o, Power.Ray r) {
        double step = r.pace() / 20;
        Vec3 to;
        if (r.seeks()) {
            ServerPlayer near = null;
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || !p.isAlive() || p.position().subtract(o.at).horizontalDistance() > r.wander() + 4) continue;
                if (near == null || p.distanceToSqr(o.foot) < near.distanceToSqr(o.foot)) near = p;
            }
            to = near == null ? o.at : near.position();
        } else {
            double turn = (o.age - o.comes()) * step / r.wander();
            to = o.at.add(Math.cos(turn) * r.wander(), 0, Math.sin(turn) * r.wander());
        }
        Vec3 flat = to.subtract(o.at).multiply(1, 0, 1);
        if (flat.length() > r.wander()) flat = flat.normalize().scale(r.wander());
        Vec3 way = o.at.add(flat).subtract(o.foot).multiply(1, 0, 1);
        double far = way.length(), most = r.seeks() ? step : step * 2; // it has to come to its circle first
        Vec3 next = far <= most ? o.at.add(flat) : o.foot.add(way.scale(most / far));
        var top = Surface.top(level, (int) Math.floor(next.x), (int) Math.floor(next.z), (int) Math.floor(o.foot.y + 0.01) - 1);
        double y = top.isPresent() ? top.getAsInt() + 1 : o.foot.y;
        o.foot = new Vec3(next.x, o.foot.y + Math.clamp(y - o.foot.y, -0.6, 0.6), next.z);
    }
}
