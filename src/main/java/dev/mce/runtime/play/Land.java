package dev.mce.runtime.play;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.function.LongPredicate;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.SavedData;

/** What the land looks like from above, as far as a map of a story has needed it (D106). One for each dimension. */
final class Land extends SavedData {
    /** Every second block in both directions. */
    static final int STEP = 2;

    private static final int N = 16 / STEP, BYTES = 4, FRESH = 1200;
    private static final Factory<Land> FACTORY = new Factory<>(Land::new, Land::read);

    /** Height (two bytes), colour, depth of the water, or below 0 how high the leaves are over the ground. */
    private final Long2ObjectOpenHashMap<byte[]> all = new Long2ObjectOpenHashMap<>();

    private final Long2LongOpenHashMap when = new Long2LongOpenHashMap();
    /** Goes up when something looks different. */
    int news;

    static Land of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "mce_land");
    }

    /** Nobody has been anywhere. */
    void forget() {
        all.clear();
        when.clear();
        news++;
        setDirty();
    }

    private static Land read(CompoundTag tag, HolderLookup.Provider registries) {
        Land l = new Land();
        long[] at = tag.getLongArray("at");
        byte[] data = tag.getByteArray("data");
        int size = N * N * BYTES;
        for (int i = 0; i < at.length && (i + 1) * size <= data.length; i++) {
            byte[] one = new byte[size];
            System.arraycopy(data, i * size, one, 0, size);
            l.all.put(at[i], one);
        }
        return l;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] at = all.keySet().toLongArray();
        int size = N * N * BYTES;
        byte[] data = new byte[at.length * size];
        for (int i = 0; i < at.length; i++) System.arraycopy(all.get(at[i]), 0, data, i * size, size);
        tag.putLongArray("at", at);
        tag.putByteArray("data", data);
        return tag;
    }

    boolean has(long chunk) {
        return all.containsKey(chunk);
    }

    /** @return false when it was looked at not long ago */
    boolean look(ServerLevel level, LevelChunk chunk) {
        long key = chunk.getPos().toLong(), now = level.getGameTime();
        if (all.containsKey(key) && when.containsKey(key) && now - when.get(key) < FRESH) return false;
        when.put(key, now);
        byte[] out = new byte[N * N * BYTES];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int z = 0; z < N; z++)
            for (int x = 0; x < N; x++) sample(level, chunk, p, x * STEP, z * STEP, out, (z * N + x) * BYTES);
        if (!java.util.Arrays.equals(out, all.put(key, out))) {
            news++;
            setDirty();
        }
        return true;
    }

    private static void sample(
            ServerLevel level, LevelChunk c, BlockPos.MutableBlockPos p, int x, int z, byte[] out, int at) {
        int y = c.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), low = level.getMinBuildHeight();
        int wx = c.getPos().getBlockX(x), wz = c.getPos().getBlockZ(z);
        BlockState s = c.getBlockState(p.set(wx, y, wz));
        while (s.getMapColor(level, p) == MapColor.NONE && y > low) s = c.getBlockState(p.set(wx, --y, wz));
        int wet = s.getBlock() instanceof LeavesBlock
                ? -Math.clamp(y - c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), 1, 100)
                : 0;
        if (!s.getFluidState().isEmpty()) wet = Math.clamp(y - c.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), 1, 100);
        out[at] = (byte) (y >> 8);
        out[at + 1] = (byte) y;
        out[at + 2] = (byte) (s.getMapColor(level, p).id | air(level.getBiome(p)) << 6);
        out[at + 3] = (byte) wet;
    }

    /** What grass looks like there: 0 usual, 1 dry, 2 cold, 3 lush. */
    private static int air(Holder<Biome> at) {
        var c = at.value().getModifiedClimateSettings();
        if (c.temperature() >= 1.1f) return 1;
        if (c.temperature() <= 0.31f) return 2;
        return c.temperature() >= 0.75f && c.downfall() >= 0.85f ? 3 : 0;
    }

    /**
     * A square of the land for the client, packed.
     *
     * @param seen which chunks the player knows; of others nothing is told
     */
    String packed(int x0, int z0, int cells, int step, LongPredicate seen) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DeflaterOutputStream to = new DeflaterOutputStream(out)) {
            byte[] none = new byte[BYTES];
            for (int j = 0; j < cells; j++)
                for (int i = 0; i < cells; i++) {
                    int x = x0 + i * step, z = z0 + j * step;
                    long key = ChunkPos.asLong(x >> 4, z >> 4);
                    byte[] one = seen.test(key) ? all.get(key) : null;
                    if (one == null) to.write(none);
                    else to.write(one, (((z & 15) / STEP) * N + (x & 15) / STEP) * BYTES, BYTES);
                }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }
}
