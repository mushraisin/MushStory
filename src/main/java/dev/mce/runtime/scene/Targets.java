package dev.mce.runtime.scene;

import dev.mce.MceServices;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Prop;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.CarryPayloads;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The things of one live scene that players can strike by hand and with arrows, however they move (D278). */
final class Targets {
    /** Ticks between two blows of one player. */
    private static final int REST = 5;
    /** What a client sees is a little behind, and a large step may lie between. */
    private static final double SLACK = 2.5;

    private final SceneInstance scene;
    private final Consumer<CustomPacketPayload> tell;
    private final List<Prop> all;
    /** What is left of those that were struck. */
    private final Map<String, Integer> left = new LinkedHashMap<>();
    private final Map<UUID, Integer> struck = new HashMap<>();
    private final Map<String, Vec3> was = new HashMap<>();

    Targets(SceneInstance scene, Consumer<CustomPacketPayload> tell) {
        this.scene = scene;
        this.tell = tell;
        all = scene.live() ? scene.timeline.definition().props().stream().filter(p -> p.target().isPresent()).toList() : List.of();
    }

    private record Ball(Vec3 at, double wide) {}

    /** Where it is now, or null while it is not there. */
    private Ball ball(Prop p) {
        if (left.getOrDefault(p.id(), 1) <= 0) return null;
        var props = scene.timeline.props();
        var seen = props.at(p.id(), scene.clock.tick(), props.rough()).filter(s -> s.visible()).orElse(null);
        if (seen == null) return null;
        V3 at = scene.frame.toWorld(seen.origin().point(p.turnsAround()));
        return new Ball(new Vec3(at.x(), at.y(), at.z()), p.target().orElseThrow().wide() * seen.scale().x());
    }

    /** Arrows and snowballs that fly into one of them. */
    void tick() {
        for (Prop p : all) {
            Ball b = ball(p);
            Vec3 before = b == null ? was.remove(p.id()) : was.put(p.id(), b.at);
            if (b == null) continue;
            Vec3 way = before == null ? Vec3.ZERO : b.at.subtract(before);
            for (Projectile e : scene.level.getEntitiesOfClass(Projectile.class, AABB.ofSize(b.at, 0, 0, 0).inflate(b.wide + 4))) {
                // seen from the thing: it stands still and the arrow comes
                Vec3 to = e.position(), from = new Vec3(e.xo, e.yo, e.zo).add(way);
                if (e.isRemoved() || e.onGround() || far(b.at, from, to) > b.wide + 0.25) continue;
                Entity owner = e.getOwner();
                ServerPlayer by = owner instanceof ServerPlayer s ? s : null;
                if (e instanceof dev.mce.runtime.power.Shot s) {
                    hit(by, p, to, s.blows());
                    s.lands(to, null, true);
                } else {
                    e.discard();
                    hit(by, p, to, 1);
                }
                if (left.getOrDefault(p.id(), 1) <= 0) break;
            }
        }
    }

    /** How near the way from one point to another comes to the middle. */
    static double far(Vec3 middle, Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        double l = way.lengthSqr(), k = l < 1e-9 ? 0 : Math.clamp(middle.subtract(from).dot(way) / l, 0, 1);
        return middle.distanceTo(from.add(way.scale(k)));
    }

    /** The client of a player says that they have struck it by hand. */
    void strikes(ServerPlayer p, String id) {
        if (p.isSpectator() || p.isDeadOrDying()) return;
        Prop t = all.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        Ball b = t == null ? null : ball(t);
        int now = p.server.getTickCount();
        if (b == null || now - struck.getOrDefault(p.getUUID(), -REST) < REST) return;
        if (p.getEyePosition().distanceTo(b.at) > p.entityInteractionRange() + b.wide + SLACK) return;
        struck.put(p.getUUID(), now);
        hit(p, t, p.getEyePosition(), 1);
    }

    /** A ray through the air strikes the first of them. @return how far it comes */
    double beam(ServerPlayer p, Vec3 from, Vec3 to, int blows) {
        double best = from.distanceTo(to);
        Vec3 way = to.subtract(from).normalize();
        Prop met = null;
        for (Prop t : all) {
            Ball b = ball(t);
            if (b == null || far(b.at, from, to) > b.wide) continue;
            double along = b.at.subtract(from).dot(way), at = Math.max(0, along - Math.sqrt(Math.max(0, b.wide * b.wide - Math.pow(far(b.at, from, to), 2))));
            if (at >= best) continue;
            best = at;
            met = t;
        }
        if (met != null) hit(p, met, from, blows);
        return best;
    }

    /** All of them around a place take their share. */
    void blast(ServerPlayer p, Vec3 at, double wide, int blows) {
        for (Prop t : all) {
            Ball b = ball(t);
            double far = b == null ? wide : Math.max(0, b.at.distanceTo(at) - b.wide);
            if (far < wide) hit(p, t, at, (int) Math.max(1, Math.round(blows * (1 - 0.6 * far / wide))));
        }
    }

    private void hit(ServerPlayer p, Prop t, Vec3 from, int blows) {
        int now = left.getOrDefault(t.id(), t.target().orElseThrow().hits()) - blows;
        left.put(t.id(), Math.max(0, now));
        tell.accept(new CarryPayloads.Struck(scene.id, t.id(), Math.max(0, now), true));
        if (now > 0) return;
        // an arrow of nobody counts for the one who is nearest: else a common goal could not be reached
        ServerPlayer by = p != null ? p : scene.viewers.stream()
                .map(scene.level.getServer().getPlayerList()::getPlayer)
                .filter(x -> x != null && x.serverLevel() == scene.level)
                .min(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(from)))
                .orElse(null);
        if (by != null) MceServices.get().triggers().did(by, Deed.Does.TARGET, t.id());
    }

    Map<String, Integer> left() {
        return Map.copyOf(left);
    }

    /** The scene begins once more: what was broken in it stays so, as long as one still stands. */
    void goesOn(Map<String, Integer> had) {
        if (all.stream().noneMatch(p -> had.getOrDefault(p.id(), 1) > 0)) return;
        left.putAll(had);
        send(tell);
    }

    /** Somebody sees the scene from now on. */
    void send(Consumer<CustomPacketPayload> to) {
        left.forEach((id, n) -> to.accept(new CarryPayloads.Struck(scene.id, id, n, false)));
    }
}
