package dev.mce.runtime.story;

import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import java.util.Optional;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** Puts a player somewhere else at once. */
public final class Travel {
    private Travel() {}

    /** @param turn how a block put there is turned */
    public record Spot(ServerLevel level, Vec3 pos, Rotation turn) {}

    /** A place in the space of an anchor, or as an offset from the player; empty when the anchor is not set. */
    public static Optional<Spot> spot(ServerPlayer p, V3 at, Optional<String> anchor) {
        if (anchor.isEmpty())
            return Optional.of(new Spot(p.serverLevel(), p.position().add(at.x(), at.y(), at.z()), Rotation.NONE));
        return AnchorStore.get(p.server).find(anchor.get()).map(a -> {
            V3 w = a.frame().toWorld(at);
            ServerLevel other = p.server.getLevel(a.dimension());
            return new Spot(other != null ? other : p.serverLevel(), new Vec3(w.x(), w.y(), w.z()), a.frame().turn());
        });
    }

    /**
     * In the space of an anchor, or as an offset from the player without one (D1).
     *
     * @return false when the anchor is not set
     */
    public static boolean go(ServerPlayer p, V3 to, Optional<V3> rot, Optional<String> anchor) {
        Vec3 pos = p.position().add(to.x(), to.y(), to.z());
        float yaw = p.getYRot(), pitch = p.getXRot(), zero = 0;
        ServerLevel level = p.serverLevel();
        if (anchor.isPresent()) {
            Optional<AnchorStore.Anchor> a = AnchorStore.get(p.server).find(anchor.get());
            if (a.isEmpty()) return false;
            V3 w = a.get().frame().toWorld(to);
            pos = new Vec3(w.x(), w.y(), w.z());
            yaw = zero = a.get().yaw();
            ServerLevel other = p.server.getLevel(a.get().dimension());
            if (other != null) level = other;
        }
        if (rot.isPresent()) {
            pitch = (float) rot.get().x();
            yaw = zero + (float) rot.get().y();
        }
        p.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), yaw, pitch);
        return true;
    }
}
