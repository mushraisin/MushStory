package dev.mce.runtime.play;

import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Where one who is brought to a place can stand. */
final class Footing {
    private Footing() {}

    static Vec3 of(ServerPlayer p, ServerLevel level, Vec3 pos) {
        return clear(level, new Vec3(pos.x, height(p, level, pos), pos.z));
    }

    /** The ground may have changed, or the author did not look at it: not inside of a block and not up in the air. */
    private static double height(ServerPlayer p, ServerLevel level, Vec3 pos) {
        BlockPos at = BlockPos.containing(pos);
        level.getChunk(at);
        var box = p.getDimensions(Pose.STANDING);
        double y = pos.y;
        IntPredicate free = by -> level.noCollision(p, box.makeBoundingBox(pos.x, pos.y + by, pos.z));
        for (int i = 0; i < 12; i++)
            if (free.test(i)) {
                int down = i;
                while (at.getY() + down > level.getMinBuildHeight()
                        && free.test(down - 1)
                        && level.getFluidState(at.above(down - 1)).isEmpty()) down--;
                return y + (at.getY() + down > level.getMinBuildHeight() ? down : i);
            }
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
    }

    /** Beside a tree, not on top of it. */
    private static Vec3 clear(ServerLevel level, Vec3 at) {
        if (!tree(level, BlockPos.containing(at).below())) return at;
        for (int r = 1; r <= 9; r++)
            for (int i = 0; i < 8; i++) {
                int x = Mth.floor(at.x + r * Math.cos(i * Math.PI / 4)),
                        z = Mth.floor(at.z + r * Math.sin(i * Math.PI / 4));
                level.getChunk(x >> 4, z >> 4);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (Math.abs(y - at.y) < 24 && !tree(level, new BlockPos(x, y - 1, z)))
                    return new Vec3(x + 0.5, y, z + 0.5);
            }
        return at;
    }

    private static boolean tree(ServerLevel level, BlockPos at) {
        var b = level.getBlockState(at);
        return b.is(BlockTags.LEAVES) || b.is(BlockTags.LOGS);
    }
}
