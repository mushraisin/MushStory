package dev.mce.runtime.terrain;

import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** The ground one walks on near a height (D280); trees are not ground, and under a roof it is the floor. */
public final class Surface {
    /** So far up and down it is looked for. */
    public static final int REACH = 24;

    private Surface() {}

    public static boolean solid(BlockGetter level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        return !s.isAir() && !tree(s) && s.isCollisionShapeFullBlock(level, at);
    }

    static boolean tree(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES);
    }

    /** The highest block of it, nothing where there is water or no ground at all. */
    public static OptionalInt top(BlockGetter level, int x, int z, int near) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, near, z);
        if (solid(level, at)) {
            for (int i = 0; i < REACH; i++) if (!solid(level, at.setY(near + i + 1))) return OptionalInt.of(near + i);
            return OptionalInt.empty();
        }
        for (int i = 0; i <= REACH; i++) {
            at.setY(near - i);
            if (!level.getFluidState(at).isEmpty()) return OptionalInt.empty();
            if (solid(level, at)) return OptionalInt.of(near - i);
        }
        return OptionalInt.empty();
    }

    /** A number from 0 to 1 that is always the same for a place. */
    public static double chance(int x, int y, int z) {
        long h = x * 341873128712L + z * 132897987541L + y * 42317861L;
        h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 32) * 0x94D049BB133111EBL;
        return (h >>> 40) / (double) (1 << 24);
    }

    /** The same, but going over softly along a line. */
    static double soft(double at, int line) {
        int low = (int) Math.floor(at);
        double in = at - low, s = in * in * (3 - 2 * in);
        return chance(low, line, 7) * (1 - s) + chance(low + 1, line, 7) * s;
    }
}
