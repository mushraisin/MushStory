package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Travel;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where a pane of glass is (D113).
 *
 * @param at the middle of its lower edge
 * @param look the way one looks when one looks into it
 */
record GlassPlace(ServerLevel level, Vec3 at, Direction look) {
    /**
     * @param wall whether it hangs on what is ahead; otherwise it is right there
     * @param open so far ahead it is when there is no wall
     */
    static Optional<GlassPlace> find(
            ServerPlayer p, V3 pos, Optional<String> anchor, double turn, int wide, boolean wall, double open) {
        var spot = Travel.spot(p, pos, anchor);
        if (spot.isEmpty()) return Optional.empty();
        ServerLevel level = spot.get().level();
        Vec3 from = spot.get().pos();
        float yaw = anchor.flatMap(AnchorStore.get(p.server)::find)
                .map(AnchorStore.Anchor::yaw)
                .orElse(p.getYRot());
        Direction look = Direction.fromYRot(yaw + turn);
        return Optional.of(new GlassPlace(level, RoomCut.hang(level, from, look, wide, wall, open), look));
    }

    /** What is seen of it, {@code back} of the wall or before it. */
    AABB box(int wide, int tall, boolean back) {
        return RoomCut.box(at, look, wide, tall, back);
    }

    JsonObject cut(AABB box) {
        return RoomCut.cut(level, box);
    }
}
