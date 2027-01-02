package dev.mce.runtime.scene;

import dev.mce.data.model.V3;
import dev.mce.runtime.net.CarryPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.scene.CarriedStore.Cell;
import dev.mce.runtime.timeline.Place;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Characters, animals, carts and things that lie on a piece of the world when it leaves (D279). Players go by themselves. */
final class Passengers {
    /** @param at where they were, in the world as it was before the piece left */
    private record One(Entity who, String prop, Vec3 at, float yaw) {}

    private final SceneInstance scene;
    private final List<One> all = new ArrayList<>();

    Passengers(SceneInstance scene) {
        this.scene = scene;
    }

    void take(String prop, List<Cell> cells, AABB room) {
        Set<BlockPos> there = new HashSet<>();
        cells.forEach(c -> there.add(c.pos()));
        for (Entity e : scene.level.getEntities((Entity) null, room.expandTowards(0, 1, 0), Passengers::goes))
            if (stands(e, there)) all.add(new One(e, prop, e.position(), e.getYRot()));
    }

    private static boolean goes(Entity e) {
        return !(e instanceof Player) && !(e instanceof HangingEntity) && !e.isPassenger() && !e.isSpectator();
    }

    private static boolean stands(Entity e, Set<BlockPos> there) {
        AABB feet = e.getBoundingBox().setMaxY(e.getY() + 0.1).setMinY(e.getY() - 0.6);
        return BlockPos.betweenClosedStream(feet).anyMatch(there::contains);
    }

    void send(ServerPlayer p) {
        for (One o : all) MceNetwork.send(p, told(o, o.prop));
    }

    private CarryPayloads.Aboard told(One o, String prop) {
        return new CarryPayloads.Aboard(o.who.getId(), scene.id, prop, o.at.x, o.at.y, o.at.z);
    }

    /** They do not fall and do not go away while it moves. */
    void tick() {
        all.removeIf(o -> o.who.isRemoved());
        for (One o : all) put(o);
    }

    private void put(One o) {
        var props = scene.timeline.props();
        var seen = props.at(o.prop, scene.clock.tick(), props.rough()).orElse(null);
        if (seen == null) return;
        V3 from = scene.timeline.definition().props().stream()
                .filter(p -> p.id().equals(o.prop)).findFirst().flatMap(dev.mce.data.model.Prop::blocks).orElseThrow().origin();
        V3 in = scene.frame.toLocal(new V3(o.at.x, o.at.y, o.at.z));
        Place now = seen.origin();
        V3 to = scene.frame.toWorld(now.point(new V3(in.x() - from.x(), in.y() - from.y(), in.z() - from.z())));
        o.who.setPos(to.x(), to.y(), to.z());
        o.who.setDeltaMovement(Vec3.ZERO);
        o.who.resetFallDistance();
        o.who.setOnGround(true);
        float yaw = o.yaw + now.yaw();
        o.who.setYRot(yaw);
        if (o.who instanceof Mob m) {
            m.getNavigation().stop();
            m.setYBodyRot(yaw);
        }
    }

    void end(boolean cut) {
        for (One o : all) {
            if (o.who.isRemoved()) continue;
            if (cut) o.who.setPos(o.at);
            else {
                put(o);
                o.who.setPos(o.who.getX(), o.who.getY() + 0.002, o.who.getZ()); // never inside of the blocks it has become
            }
            scene.viewers.forEach(id -> {
                if (scene.level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) MceNetwork.send(p, told(o, ""));
            });
        }
        all.clear();
    }
}
