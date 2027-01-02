package dev.mce.runtime.power;

import com.google.gson.JsonObject;
import dev.mce.data.model.Power;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.Zones;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Shields of light (D282): what does not get through them, and what it costs them. */
public final class Domes {
    /** Whoever pushes against it or strikes it does so no more often, in ticks. */
    private static final int BLOWS = 20;
    /** It is left alone so long before it heals. */
    private static final int QUIET = 100;
    /** Whoever is deeper in it was brought there by the story. */
    private static final double BROUGHT = 4;

    private Domes() {}

    public static void listen(IEventBus bus) {
        bus.addListener(EntityTickEvent.Pre.class, e -> {
            if (e.getEntity() instanceof Projectile p && p.level() instanceof ServerLevel l && flies(l, p)) e.setCanceled(true);
        });
        bus.addListener(ProjectileImpactEvent.class, e -> {
            if (e.getProjectile().level() instanceof ServerLevel l
                    && first(l, (o, d) -> d.shots() && crosses(o, d, e.getProjectile().position(), e.getRayTraceResult().getLocation())) != null)
                e.setCanceled(true); // the shield was before it
        });
        bus.addListener(ExplosionEvent.Detonate.class, e -> {
            if (e.getLevel() instanceof ServerLevel l) blast(l, e);
        });
    }

    private interface Which {
        boolean is(OpenPower o, Power.Dome d);
    }

    private static OpenPower first(ServerLevel level, Which which) {
        for (OpenPower o : Powers.get(level.getServer()).all)
            if (o.level == level.dimension() && o.what instanceof Power.Dome d && o.works() && which.is(o, d)) return o;
        return null;
    }

    static boolean in(OpenPower o, Power.Dome d, Vec3 at) {
        return at.distanceToSqr(o.at) < d.radius() * d.radius();
    }

    /** From the side that is kept out to the other one. */
    private static boolean crosses(OpenPower o, Power.Dome d, Vec3 from, Vec3 to) {
        if (in(o, d, from) == d.inward() && in(o, d, to) != d.inward()) return true;
        if (d.inward() || in(o, d, from)) return false;
        Vec3 way = to.subtract(from); // a fast one may fly through all of it at once
        double t = Math.clamp(o.at.subtract(from).dot(way) / Math.max(1e-9, way.lengthSqr()), 0, 1);
        return in(o, d, from.add(way.scale(t)));
    }

    // --- what flies ---

    /** @return true when it is gone */
    private static boolean flies(ServerLevel level, Projectile p) {
        Vec3 v = p.getDeltaMovement(), from = p.position();
        OpenPower o = first(level, (x, d) -> d.shots() && crosses(x, d, from, from.add(v)) && !(!d.players() && p.getOwner() instanceof ServerPlayer));
        if (o == null) return false;
        Power.Dome d = (Power.Dome) o.what;
        Vec3 at = edge(o, d, from);
        double harm = p instanceof Shot s ? s.blows() * dev.mce.data.model.Gun.BLOW : p instanceof AbstractArrow a ? Math.max(1, a.getBaseDamage() * v.length()) : 3;
        hit(level, o, d, at, harm);
        Vec3 out = at.subtract(o.at).normalize().scale(d.inward() ? -1 : 1);
        if (!(p instanceof AbstractArrow)) {
            if (p instanceof Shot s) s.lands(at, null, true);
            p.discard();
            return true;
        }
        p.setPos(at.add(out.scale(0.3)));
        p.setDeltaMovement(v.subtract(out.scale(2 * v.dot(out))).scale(0.15)); // it springs off and falls down
        p.hurtMarked = true;
        return false;
    }

    /** A ray of a weapon strikes the first shield in its way. @return how far it comes */
    static double stops(ServerLevel level, ServerPlayer by, Vec3 from, Vec3 to, double harm) {
        double best = from.distanceTo(to);
        OpenPower met = null;
        Vec3 way = to.subtract(from).normalize();
        for (OpenPower o : Powers.get(level.getServer()).all) {
            if (o.level != level.dimension() || !(o.what instanceof Power.Dome d) || !o.works() || !d.shots() || !d.players() || !crosses(o, d, from, to)) continue;
            Vec3 on = o.at.subtract(from);
            double b = on.dot(way), c = b * b - on.lengthSqr() + d.radius() * d.radius();
            double at = c < 0 ? best : d.inward() ? b + Math.sqrt(c) : b - Math.sqrt(c);
            if (at < 0 || at >= best) continue;
            best = at;
            met = o;
        }
        if (met != null) hit(level, met, (Power.Dome) met.what, from.add(way.scale(best)), harm);
        return best;
    }

    private static void blast(ServerLevel level, ExplosionEvent.Detonate e) {
        Vec3 from = e.getExplosion().center();
        for (OpenPower o : List.copyOf(Powers.get(level.getServer()).all)) {
            if (o.level != level.dimension() || !(o.what instanceof Power.Dome d) || !o.works() || !d.shots()) continue;
            boolean in = in(o, d, from);
            if (in != d.inward()) continue; // within it is not stopped by it
            Predicate<Vec3> safe = at -> in(o, d, at) != in;
            boolean met = e.getAffectedBlocks().removeIf(b -> safe.test(b.getCenter())) | e.getAffectedEntities().removeIf(x -> safe.test(x.getBoundingBox().getCenter()));
            double far = Math.abs(from.distanceTo(o.at) - d.radius()), wide = e.getExplosion().radius() * 2;
            if (met || far < wide) hit(level, o, d, edge(o, d, from), 4 + 10 * Math.max(0, 1 - far / wide));
        }
    }

    /** The nearest place on it. */
    private static Vec3 edge(OpenPower o, Power.Dome d, Vec3 at) {
        Vec3 out = at.subtract(o.at);
        if (out.lengthSqr() < 1e-6) out = new Vec3(0, 1, 0);
        return o.at.add(out.normalize().scale(d.radius()));
    }

    static void hit(ServerLevel level, OpenPower o, Power.Dome d, Vec3 at, double harm) {
        if (o.gone >= 0) return;
        o.quiet = 0;
        if (d.strength() > 0) o.left = Math.max(0, o.left - harm);
        JsonObject j = new JsonObject();
        j.addProperty("id", o.id);
        j.add("hit", OpenPower.vec(at));
        j.addProperty("hard", Math.min(1, 0.35 + harm / 12));
        j.addProperty("left", o.left);
        Powers.send(o, j);
        if (d.strength() > 0 && o.left <= 0) Powers.get(level.getServer()).breaks(level, o, d);
    }

    // --- who walks ---

    static void tick(ServerLevel level, OpenPower o, Power.Dome d) {
        if (!o.works()) return;
        if (d.heals() > 0 && o.quiet > QUIET && o.left < d.strength()) {
            o.left = Math.min(d.strength(), o.left + d.heals() / 20);
            if (o.age % 10 == 0 || o.left >= d.strength()) {
                JsonObject j = new JsonObject();
                j.addProperty("id", o.id);
                j.addProperty("left", o.left);
                Powers.send(o, j);
            }
        }
        if (d.monsters()) {
            AABB room = AABB.ofSize(o.at, d.radius() * 2 + 2, d.radius() * 2 + 2, d.radius() * 2 + 2);
            for (Mob m : level.getEntitiesOfClass(Mob.class, room, x -> x instanceof Enemy && !(x instanceof NpcEntity))) keeps(level, o, d, m);
        }
        if (d.players())
            for (ServerPlayer p : List.copyOf(level.players())) { // their own game stops them; this is for who got through
                if (Zones.free(p, p.isCreative())) continue;
                boolean in = in(o, d, p.position());
                double deep = Math.abs(p.position().distanceTo(o.at) - d.radius());
                if (!in && !d.inward() || in && d.inward()) o.in.remove(p.getUUID()); // where they belong
                else if (deep < 0.6 || o.in.contains(p.getUUID())) continue;
                else if (deep > BROUGHT || o.age < o.comes() + 10) o.in.add(p.getUUID()); // the story has put them there
                else {
                    Vec3 to = out(o, d, p, 0.5);
                    p.teleportTo(level, to.x, to.y, to.z, p.getYRot(), p.getXRot());
                }
            }
    }

    private static void keeps(ServerLevel level, OpenPower o, Power.Dome d, Mob m) {
        Vec3 was = new Vec3(m.xo, m.yo, m.zo), now = m.position();
        boolean belongs = in(o, d, now) == d.inward();
        if (belongs || in(o, d, was) != d.inward()) return; // it has been on the wrong side before
        Vec3 to = out(o, d, m, 0.35), away = to.subtract(o.at).normalize().scale(d.inward() ? -0.25 : 0.25);
        m.setPos(to);
        m.setDeltaMovement(away.x, 0.1, away.z);
        m.hurtMarked = true;
        if ((m.tickCount + m.getId()) % BLOWS != 0 && o.quiet < BLOWS) return;
        var harm = m.getAttribute(Attributes.ATTACK_DAMAGE);
        hit(level, o, d, edge(o, d, m.getBoundingBox().getCenter()), harm == null ? 1 : harm.getValue());
    }

    /** Just before it, on the side where one belongs, at the same height. */
    private static Vec3 out(OpenPower o, Power.Dome d, Entity e, double more) {
        double r = d.radius() + (d.inward() ? -more : more), y = Math.clamp(e.getY() - o.at.y, -r, r);
        double wide = Math.sqrt(Math.max(0, r * r - y * y)), x = e.getX() - o.at.x, z = e.getZ() - o.at.z, far = Math.hypot(x, z);
        if (far < 1e-3) return e.position();
        return new Vec3(o.at.x + x / far * wide, e.getY(), o.at.z + z / far * wide);
    }

    /** A player strikes it. */
    public static void struck(ServerPlayer p, JsonObject told) {
        if (!told.has("strike") || p.isSpectator() || p.isDeadOrDying()) return;
        int id = told.get("strike").getAsInt();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        OpenPower o = first(p.serverLevel(), (x, d) -> x.id == id && d.players() && in(x, d, eye) == d.inward());
        if (o == null || !(o.what instanceof Power.Dome d) || Math.abs(eye.distanceTo(o.at) - d.radius()) > 6) return;
        if (p.getPersistentData().getInt("mce_strikes") > p.server.getTickCount() - 5 && p.getPersistentData().getInt("mce_strikes") <= p.server.getTickCount()) return;
        p.getPersistentData().putInt("mce_strikes", p.server.getTickCount());
        Vec3 to = o.at.subtract(eye);
        double b = to.dot(look), c = b * b - to.lengthSqr() + d.radius() * d.radius();
        Vec3 at = c > 0 ? eye.add(look.scale(d.inward() ? b + Math.sqrt(c) : b - Math.sqrt(c))) : edge(o, d, eye);
        hit(p.serverLevel(), o, d, at, p.getAttributeValue(Attributes.ATTACK_DAMAGE));
    }
}
