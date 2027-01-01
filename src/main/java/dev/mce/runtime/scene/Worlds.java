package dev.mce.runtime.scene;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;

/**
 * Every world is a place of its own (D231): {@code world_the_nether} stands for where one arrives there, so all that can name
 * a place - scenes, travels, gates, characters - can lead into another world, of other mods too. The author may set the
 * place anew like any other.
 */
public final class Worlds {
    private static final String MARK = "world_";
    /** So many pieces of land around are looked at for a good place. */
    private static final int TRIES = 24, APART = 24;

    private Worlds() {}

    /** The name of the place where one arrives in a world. */
    public static String name(ResourceLocation world) {
        String own = world.getNamespace().equals("minecraft") ? "" : world.getNamespace() + "_";
        return MARK + (own + world.getPath()).replaceAll("[^a-z0-9_]", "_");
    }

    /** Whether it is a world of its own and not the land the locations of the author lie in. */
    public static boolean own(ResourceLocation world) {
        return !(world.getNamespace().equals("mce") && world.getPath().startsWith("stage"));
    }

    static Optional<AnchorStore.Anchor> find(MinecraftServer server, String name) {
        if (server == null || !name.startsWith(MARK)) return Optional.empty();
        for (ServerLevel level : server.getAllLevels()) {
            ResourceKey<Level> key = level.dimension();
            if (!own(key.location()) || !name(key.location()).equals(name)) continue;
            BlockPos at = arrival(level);
            return Optional.of(new AnchorStore.Anchor(key, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, open(level, at)));
        }
        return Optional.empty();
    }

    /** One arrives looking where most room is. */
    private static float open(ServerLevel level, BlockPos at) {
        net.minecraft.core.Direction best = net.minecraft.core.Direction.SOUTH;
        int most = -1;
        for (var way : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int far = 0;
            while (far < 12 && level.getBlockState(at.above().relative(way, far + 1)).isAir()) far++;
            if (far > most) {
                most = far;
                best = way;
            }
        }
        return best.toYRot();
    }

    private static BlockPos arrival(ServerLevel level) {
        if (level.dimension() == Level.END) {
            BlockPos at = ServerLevel.END_SPAWN_POINT.below();
            EndPlatformFeature.createEndPlatform(level, at.below(), false);
            return at;
        }
        BlockPos spawn = level.getServer().overworld().getSharedSpawnPos();
        double scale = level.getServer().overworld().dimensionType().coordinateScale() / level.dimensionType().coordinateScale();
        BlockPos from = BlockPos.containing(spawn.getX() * scale, 0, spawn.getZ() * scale);
        BlockPos any = null;
        int x = 0, z = 0, dx = 0, dz = -1;
        for (int i = 0; i < TRIES; i++) { // round and round, further each time
            BlockPos at = stand(level, from.offset(x * APART, 0, z * APART));
            if (at != null && roomy(level, at)) return at;
            if (any == null) any = at;
            if (x == z || x < 0 && x == -z || x > 0 && x == 1 - z) {
                int turn = dx;
                dx = -dz;
                dz = turn;
            }
            x += dx;
            z += dz;
        }
        return any != null ? any : made(level, from);
    }

    /** Not in a thicket or a crack: most of what is around the head is air. */
    private static boolean roomy(ServerLevel level, BlockPos at) {
        int free = 0;
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-3, 1, -3), at.offset(3, 3, 3))) if (level.getBlockState(b).isAir()) free++;
        return free >= 120; // of 147
    }

    /** Where two blocks are free over firm ground, or null. */
    private static BlockPos stand(ServerLevel level, BlockPos in) {
        level.getChunkAt(in);
        int low = level.getMinBuildHeight() + 1;
        if (!level.dimensionType().hasCeiling()) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, in.getX(), in.getZ());
            BlockPos at = in.atY(y);
            return y > low && free(level, at) ? at : null;
        }
        int top = level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 6;
        BlockPos first = null;
        for (int y = Math.max(low, 32); y < top; y++) {
            BlockPos at = in.atY(y);
            if (!free(level, at) || !level.getBlockState(at.above(2)).isAir()) continue;
            if (roomy(level, at)) return at;
            if (first == null) first = at;
        }
        return first;
    }

    private static boolean free(ServerLevel level, BlockPos at) {
        BlockState on = level.getBlockState(at.below());
        if (on.is(BlockTags.LEAVES) || on.is(BlockTags.WART_BLOCKS)) return false; // the top of a tree
        if (!on.isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) return false;
        for (BlockPos b : new BlockPos[] {at, at.above()})
            if (!level.getBlockState(b).getCollisionShape(level, b).isEmpty()
                    || level.getFluidState(b).is(FluidTags.LAVA)
                    || level.getFluidState(b).is(FluidTags.WATER)) return false;
        return true;
    }

    /** Nothing but water, lava or emptiness: a small floor is laid. */
    private static BlockPos made(ServerLevel level, BlockPos in) {
        int y = level.dimensionType().hasCeiling() ? 70 : Math.max(level.getSeaLevel() + 1, 65);
        BlockPos at = in.atY(y);
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 2, 2)))
            level.setBlockAndUpdate(
                    b, (b.getY() < y ? Blocks.POLISHED_DEEPSLATE : Blocks.AIR).defaultBlockState());
        return at;
    }
}
