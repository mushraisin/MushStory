package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Travel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Where a pane of glass is (D113).
 *
 * @param at the middle of its lower edge
 * @param look the way one looks when one looks into it
 */
record GlassPlace(ServerLevel level, Vec3 at, Direction look) {
    private static final double FAR = 8;
    /** So far to the sides, up, down and into it the room is seen. */
    static final int SIDE = 9, UP = 4, DOWN = 2, DEEP = 18;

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
        Vec3 way = Vec3.atLowerCornerOf(look.getNormal());
        double low = Math.floor(from.y + 0.01);
        Vec3 at = from;
        if (wall) {
            Vec3 eye = new Vec3(from.x, low + 1.5, from.z);
            var hit = level.clip(new ClipContext(
                    eye,
                    eye.add(way.scale(FAR)),
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    CollisionContext.empty()));
            // without a wall it stands in the open
            at = hit.getType() == HitResult.Type.MISS ? from.add(way.scale(open)) : hit.getLocation();
        }
        // in the middle of a block or between two
        double half = wide % 2 == 0 ? 0 : 0.5;
        boolean x = look.getAxis() == Direction.Axis.X;
        double side = x ? at.z : at.x, ahead = x ? at.x : at.z;
        side = half == 0 ? Math.round(side) : Math.floor(side) + 0.5;
        ahead = wall ? Math.round(ahead * 16) / 16.0 : Math.floor(ahead + 0.5);
        return Optional.of(new GlassPlace(level, new Vec3(x ? ahead : side, low, x ? side : ahead), look));
    }

    /** What is seen of it, {@code back} of the wall or before it. */
    AABB box(int wide, int tall, boolean back) {
        Vec3 way = Vec3.atLowerCornerOf(look.getNormal()).scale(back ? -1 : 1);
        Vec3 side = Vec3.atLowerCornerOf(look.getClockWise().getNormal()).scale(wide / 2.0 + SIDE);
        return new AABB(
                at.add(side).add(0, -DOWN, 0),
                at.subtract(side).add(way.scale(DEEP)).add(0, tall + UP, 0));
    }

    /** The blocks and the light there: how many, kind, light, again and again. */
    JsonObject cut(AABB box) {
        BlockPos min = BlockPos.containing(box.minX + 0.01, box.minY + 0.01, box.minZ + 0.01),
                max = BlockPos.containing(box.maxX - 0.01, box.maxY - 0.01, box.maxZ - 0.01);
        Map<BlockState, Integer> kinds = new LinkedHashMap<>();
        JsonArray runs = new JsonArray();
        int count = 0, kind = -1, light = -1;
        for (BlockPos b : BlockPos.betweenClosed(min, max)) {
            BlockState s = level.getBlockState(b);
            int k = kinds.computeIfAbsent(s, x -> kinds.size());
            int l = s.isSolidRender(level, b)
                    ? 0
                    : level.getBrightness(LightLayer.SKY, b) << 4 | level.getBrightness(LightLayer.BLOCK, b);
            if (k == kind && l == light) {
                count++;
                continue;
            }
            put(runs, count, kind, light);
            count = 1;
            kind = k;
            light = l;
        }
        put(runs, count, kind, light);
        JsonObject o = new JsonObject();
        o.add("min", OwnRun.json(List.of(Vec3.atLowerCornerOf(min))).get(0));
        o.add("max", OwnRun.json(List.of(Vec3.atLowerCornerOf(max))).get(0));
        JsonArray names = new JsonArray();
        kinds.keySet().forEach(s -> names.add(BlockStateParser.serialize(s)));
        o.add("kinds", names);
        o.add("runs", runs);
        return o;
    }

    private static void put(JsonArray to, int count, int kind, int light) {
        if (count == 0) return;
        to.add(count);
        to.add(kind);
        to.add(light);
    }
}
