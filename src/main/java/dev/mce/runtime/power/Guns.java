package dev.mce.runtime.power;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Gun;
import dev.mce.runtime.story.Inventories;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Large weapons of the world and who stands at them (D283). Where one aims is where the player who holds it looks. */
public final class Guns {
    /** So near one takes it, and so far from its handles one has let it go. */
    public static final double TAKES = 3.2, LETS = 3.5;
    /** How far over its barrel the eyes of the one who holds it are, and how low they come at most. */
    private static final double OVER = 0.95, LOWEST = 1.25;

    private static final ResourceLocation POSE = ResourceLocation.fromNamespaceAndPath("mce", "gunner");

    private Guns() {}

    // --- how it stands, for the server and for the client ---

    /** How far it is turned when somebody looks there; never beyond what it allows. */
    public static float yaw(Gun g, float base, float look) {
        float off = Mth.wrapDegrees(look - base);
        return g.sweep() >= 180 ? base + off : base + (float) Mth.clamp(off, -g.sweep(), g.sweep());
    }

    public static float pitch(float look) {
        return (float) Mth.clamp(look, -Gun.UP, Gun.DOWN);
    }

    /** Where the one who holds it stands. */
    public static Vec3 stand(Vec3 at, float yaw) {
        return at.subtract(Vec3.directionFromRotation(0, yaw).scale(Gun.BACK));
    }

    /** What its barrel goes round. */
    public static Vec3 pivot(Vec3 at) {
        return at.add(0, Gun.HIGH, 0);
    }

    /** The eyes go round with the barrel, a little over it, so that it never hides what one aims at. */
    public static Vec3 eye(Vec3 at, float yaw, float pitch) {
        Vec3 ahead = Vec3.directionFromRotation(pitch, yaw), up = Vec3.directionFromRotation(pitch - 90, yaw);
        Vec3 eye = pivot(at).subtract(ahead.scale(Gun.BACK)).add(up.scale(OVER));
        return new Vec3(eye.x, Math.max(at.y + LOWEST, eye.y), eye.z);
    }

    /** The way of a shot: to what is in the middle of the picture of the one who aims. */
    public static Vec3 way(Vec3 at, float yaw, float pitch) {
        Vec3 look = Vec3.directionFromRotation(pitch, yaw), eye = eye(at, yaw, pitch);
        return eye.add(look.scale(70)).subtract(pivot(at)).normalize();
    }

    // --- all the time ---

    static void tick(ServerLevel level, OpenPower o, Gun g) {
        if (o.loads > 0) o.loads--;
        if (o.user == null) return;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(o.user);
        if (p == null || !may(level, o, p) || p.position().distanceTo(stand(o.at, yaw(g, o.turn, p.getYRot()))) > LETS) leave(level, o);
        else {
            dev.mce.runtime.scene.Afloat.hold(p); // it may stand at an edge
            p.resetFallDistance();
        }
    }

    private static boolean may(ServerLevel level, OpenPower o, ServerPlayer p) {
        return o.gone < 0 && p.isAlive() && !p.isSpectator() && p.level() == level && !MceServices.get().npcs().busy(p.getUUID());
    }

    /** What a player does with it. */
    static void told(ServerPlayer p, OpenPower o, Gun g, String does) {
        ServerLevel level = p.serverLevel();
        switch (does) {
            case "take" -> {
                if (o.user != null || !o.works() || !may(level, o, p) || p.position().distanceTo(o.at) > TAKES + 1) return;
                for (OpenPower other : Powers.get(p.server).all) if (p.getUUID().equals(other.user)) leave(level, other);
                o.user = p.getUUID();
                o.who.add(p.getUUID());
                MceServices.get().animations().play(p, POSE, true, 1);
                Powers.meets(o, p, true, g.used());
                who(level, o);
            }
            case "leave" -> {
                if (p.getUUID().equals(o.user)) leave(level, o);
            }
            case "fire" -> {
                if (p.getUUID().equals(o.user) && may(level, o, p)) fire(p, o, g);
            }
            default -> {}
        }
    }

    static void leave(ServerLevel level, OpenPower o) {
        if (o.user == null) return;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(o.user);
        if (p != null) MceServices.get().animations().stop(p);
        if (p != null) o.in.remove(p.getUUID());
        o.user = null;
        who(level, o);
    }

    private static void who(ServerLevel level, OpenPower o) {
        JsonObject j = o.news();
        j.addProperty("user", o.user == null ? "" : o.user.toString());
        Powers.send(o, j);
    }

    // --- a shot ---

    private static void fire(ServerPlayer p, OpenPower o, Gun g) {
        if (o.loads > 0 || !o.works()) return;
        if (g.item().isPresent() && !p.gameMode.isCreative()) {
            if (Inventories.count(p, g.item().get()) < 1) return;
            Inventories.take(p, g.item().get(), 1);
        }
        o.loads = (int) Math.max(2, Math.round(g.reload() * 20));
        ServerLevel level = p.serverLevel();
        Vec3 from = pivot(o.at), way = way(o.at, yaw(g, o.turn, p.getYRot()), pitch(p.getXRot()));
        JsonObject j = o.news();
        j.addProperty("loads", o.loads);
        j.add("way", OpenPower.vec(way));
        if (g.ray()) j.add("to", OpenPower.vec(ray(p, g, from, way)));
        else {
            Shot s = new Shot(MceServices.get().npcs().types().shot(), level);
            s.begin(p, g, from, way.scale(g.speed() / 20));
            level.addFreshEntity(s);
        }
        Powers.send(o, j);
    }

    /** It goes through the air at once, up to the first thing in its way. */
    private static Vec3 ray(ServerPlayer p, Gun g, Vec3 from, Vec3 way) {
        ServerLevel level = p.serverLevel();
        HitResult wall = level.clip(new ClipContext(from, from.add(way.scale(Gun.FAR)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double far = wall.getLocation().distanceTo(from);
        far = Math.min(far, Domes.stops(level, p, from, from.add(way.scale(far)), g.harm()));
        LivingEntity met = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(way.scale(far))).inflate(1), Guns::takes)) {
            var at = e.getBoundingBox().inflate(0.25).clip(from, from.add(way.scale(far)));
            if (at.isEmpty()) continue;
            far = at.get().distanceTo(from);
            met = e;
        }
        var scenes = MceServices.get().scenes();
        double thing = scenes.beam(p, from, from.add(way.scale(far)), g.blows());
        if (thing < far) {
            far = thing;
            met = null;
        }
        Vec3 to = from.add(way.scale(far));
        if (met != null) met.hurt(level.damageSources().indirectMagic(p, p), (float) g.harm());
        if (g.burst() > 0) bursts(level, p, to, g, met, thing <= far);
        return to;
    }

    /** Players are on the same side. */
    static boolean takes(LivingEntity e) {
        return e.isAlive() && !(e instanceof Player) && !e.isSpectator();
    }

    /**
     * All around take their share; no block of the author is broken.
     *
     * @param spare has had its blow already
     * @param thing a thing of a scene has had its blow already
     */
    static void bursts(ServerLevel level, ServerPlayer by, Vec3 at, Gun g, LivingEntity spare, boolean thing) {
        double wide = g.burst();
        for (LivingEntity e : List.copyOf(level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, wide * 2, wide * 2, wide * 2), Guns::takes))) {
            double far = Math.sqrt(e.getBoundingBox().distanceToSqr(at));
            if (e == spare || far > wide) continue;
            e.hurt(level.damageSources().explosion(null, by), (float) (g.harm() * (1 - 0.6 * far / wide)));
            Vec3 out = e.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.5 * (1 - far / wide));
            e.push(out.x, 0.25, out.z);
        }
        if (!thing) MceServices.get().scenes().blast(level, by, at, wide, g.blows());
    }
}
