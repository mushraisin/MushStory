package dev.mce.runtime.terrain;

import dev.mce.data.model.Terrain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** What a wave leaves behind it (D280): on the server for good, in the picture of the editor only to be seen. */
public final class WaveLand {
    private record Column(int x, int z, double far) {}

    private final Level level;
    private final Terrain.Wave what;
    private final Vec3 middle;
    private final BiConsumer<BlockPos, BlockState> put;
    private final List<Column> land = new ArrayList<>();
    private int changed;

    public WaveLand(Level level, Terrain.Wave what, Vec3 middle, BiConsumer<BlockPos, BlockState> put) {
        this.level = level;
        this.what = what;
        this.middle = middle;
        this.put = put;
        if (what.block().isEmpty() && what.plants().isEmpty()) return;
        int r = (int) Math.ceil(what.radius()), x = (int) Math.floor(middle.x), z = (int) Math.floor(middle.z);
        for (int i = -r; i <= r; i++)
            for (int j = -r; j <= r; j++) {
                double far = Math.hypot(x + i + 0.5 - middle.x, z + j + 0.5 - middle.z);
                // its edge is ragged
                if (far + 3 * Surface.chance(x + i, 1, z + j) < what.radius()) land.add(new Column(x + i, z + j, far));
            }
        land.sort(Comparator.comparingDouble(c -> what.inward() ? -c.far : c.far));
    }

    /** Under the top of the wave the change is not seen. */
    public void until(double front) {
        double top = Terrain.Wave.WIDE / 2;
        for (; changed < land.size(); changed++) {
            Column c = land.get(changed);
            if (what.inward() ? c.far < front + top : c.far > front - top) return;
            turn(c);
        }
    }

    public void rest() {
        for (; changed < land.size(); changed++) turn(land.get(changed));
    }

    private void turn(Column c) {
        if (!level.hasChunk(c.x >> 4, c.z >> 4)) return;
        OptionalInt y = Surface.top(level, c.x, c.z, (int) Math.floor(middle.y + 0.01) - 1);
        if (y.isEmpty()) return;
        BlockPos at = new BlockPos(c.x, y.getAsInt(), c.z), over = at.above();
        if (!natural(level.getBlockState(at))) return;
        what.block().flatMap(BuiltInRegistries.BLOCK::getOptional).ifPresent(b -> {
            if (plant(level.getBlockState(over))) clear(over);
            put.accept(at, b.defaultBlockState());
        });
        if (what.plants().isEmpty() || !level.getBlockState(over).isAir() || Surface.chance(c.x, 2, c.z) > what.thick()) return;
        int which = (int) (Surface.chance(c.x, 3, c.z) * what.plants().size());
        BlockState s = BuiltInRegistries.BLOCK.getOptional(what.plants().get(which)).orElse(Blocks.AIR).defaultBlockState();
        if (s.isAir() || !s.canSurvive(level, over)) return;
        boolean tall = s.hasProperty(DoublePlantBlock.HALF);
        if (tall && !level.getBlockState(over.above()).isAir()) return;
        put.accept(over, s);
        if (tall) put.accept(over.above(), s.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** What nobody has built. */
    public static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
                || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.NYLIUM) || s.is(BlockTags.ICE) || s.is(BlockTags.WART_BLOCKS)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.CLAY) || s.is(Blocks.END_STONE) || s.is(Blocks.SOUL_SAND)
                || s.is(Blocks.SOUL_SOIL) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND) || s.is(Blocks.MAGMA_BLOCK);
    }

    public static boolean plant(BlockState s) {
        return s.getBlock() instanceof BushBlock || s.is(Blocks.SNOW) || s.is(BlockTags.REPLACEABLE) && !s.isAir() && s.getFluidState().isEmpty();
    }

    private void clear(BlockPos at) {
        if (level.getBlockState(at.above()).getBlock() instanceof DoublePlantBlock) put.accept(at.above(), Blocks.AIR.defaultBlockState());
        put.accept(at, Blocks.AIR.defaultBlockState());
    }

    /** Nothing falls off and no neighbour wakes. */
    public static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
}
