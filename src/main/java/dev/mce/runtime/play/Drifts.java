package dev.mce.runtime.play;

import dev.mce.runtime.save.PlayedWatch;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

/**
 * What bad weather leaves on the land (D135): layers of snow, sand and ash, ice, burnt ground. What was there before is kept,
 * also in the save, and comes back little by little when the weather is over.
 */
final class Drifts extends SavedData {
    enum Of {
        SNOW,
        SAND,
        ASH,
        FIRE;

        private BlockState layer() {
            return switch (this) {
                case SAND -> DriftBlocks.sand().defaultBlockState();
                case ASH -> DriftBlocks.ash().defaultBlockState();
                default -> Blocks.SNOW.defaultBlockState();
            };
        }
    }

    /** @param put what stands there now; when it is something else, somebody has changed it and it stays */
    private record Was(BlockState old, BlockState put, Of of) {}

    private static final Factory<Drifts> FACTORY = new Factory<>(Drifts::new, Drifts::read);
    /** Neighbours are not told: nothing falls or breaks. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final int REACH = 34, MOST = 60_000, CALM = 60, FULL = 7;

    private final Long2ObjectOpenHashMap<Was> all = new Long2ObjectOpenHashMap<>();
    private final LongArrayList order = new LongArrayList();
    private final Map<Of, Long> last = new EnumMap<>(Of.class);

    static Drifts of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "mce_drifts");
    }

    int size() {
        return all.size();
    }

    // --- it falls ---

    /**
     * A little falls around a player.
     *
     * @param covers how many layers there are at the end, about
     * @param stays it is not remembered what was there, so it never goes away
     */
    void fall(ServerLevel level, BlockPos around, Of of, int covers, double power, boolean stays) {
        last.put(of, level.getGameTime());
        RandomSource r = level.random;
        for (int i = (int) Math.ceil(covers * (2 + 5 * power)); i > 0; i--) {
            double a = r.nextDouble() * Math.PI * 2, far = Math.sqrt(r.nextDouble()) * REACH;
            int x = around.getX() + (int) (Math.cos(a) * far), z = around.getZ() + (int) (Math.sin(a) * far);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            var kind = r.nextInt(3) == 0 ? Heightmap.Types.MOTION_BLOCKING_NO_LEAVES : Heightmap.Types.MOTION_BLOCKING;
            one(level, level.getHeightmapPos(kind, new BlockPos(x, 0, z)), of, covers, stays);
        }
    }

    private void one(ServerLevel level, BlockPos at, Of of, int covers, boolean stays) {
        BlockState now = level.getBlockState(at), layer = of.layer();
        int high = now.is(layer.getBlock()) ? now.getValue(SnowLayerBlock.LAYERS) : 0;
        if (high == 0) {
            if (of == Of.SNOW && covers > 2 && now.isAir() && water(level, at.below())) {
                put(level, at.below(), Blocks.ICE.defaultBlockState(), of, stays);
                return;
            }
            if (!now.isAir() && !now.canBeReplaced() || !now.getFluidState().isEmpty()) return;
        }
        if (high >= wanted(level, at, covers) || !layer.canSurvive(level, at)) return;
        if (high > 0
                && !level.getEntitiesOfClass(LivingEntity.class, new AABB(at)).isEmpty()) return;
        if (now.getBlock() instanceof DoublePlantBlock)
            put(level, at.above(), Blocks.AIR.defaultBlockState(), of, stays);
        put(level, at, layer.setValue(SnowLayerBlock.LAYERS, high + 1), of, stays);
    }

    private static boolean water(ServerLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        return s.is(Blocks.WATER) && s.getFluidState().is(Fluids.WATER);
    }

    /** The land is never covered evenly, and behind a wall the wind lays down more. */
    private static int wanted(ServerLevel level, BlockPos at, int covers) {
        double wave = Math.sin(at.getX() * 0.37 + at.getZ() * 0.21) + Math.sin(at.getZ() * 0.33 - at.getX() * 0.13);
        int more = (int) Math.round(wave * 0.25 * covers);
        for (Direction d : new Direction[] {Direction.WEST, Direction.NORTH}) // from there the wind comes
        if (level.getBlockState(at.relative(d)).isCollisionShapeFullBlock(level, at.relative(d))) more += 2;
        return Math.clamp(covers + more, 1, FULL);
    }

    /** Burnt ground where a meteor has come down; what somebody has built is left alone. */
    void burn(ServerLevel level, BlockPos middle, int wide, boolean stays) {
        last.put(Of.FIRE, level.getGameTime());
        for (int x = -wide; x <= wide; x++)
            for (int z = -wide; z <= wide; z++) {
                double far = Math.hypot(x, z) + level.random.nextDouble() * 0.9;
                if (far > wide) continue;
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle.offset(x, 0, z)),
                        at = top.below();
                BlockState ground = level.getBlockState(at), over = level.getBlockState(top);
                if (!earth(ground)) continue;
                if (!over.isAir() && over.canBeReplaced()) {
                    if (over.getBlock() instanceof DoublePlantBlock)
                        put(level, top.above(), Blocks.AIR.defaultBlockState(), Of.FIRE, stays);
                    put(level, top, Blocks.AIR.defaultBlockState(), Of.FIRE, stays);
                }
                Block b = far < wide * 0.4
                        ? Blocks.MAGMA_BLOCK
                        : far < wide * 0.75 ? Blocks.BLACKSTONE : Blocks.COARSE_DIRT;
                put(level, at, b.defaultBlockState(), Of.FIRE, stays);
            }
    }

    private static boolean earth(BlockState s) {
        return s.is(BlockTags.DIRT)
                || s.is(BlockTags.SAND)
                || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(BlockTags.BASE_STONE_NETHER)
                || s.is(BlockTags.TERRACOTTA)
                || s.is(Blocks.GRAVEL);
    }

    private void put(ServerLevel level, BlockPos at, BlockState put, Of of, boolean stays) {
        long key = at.asLong();
        Was was = all.get(key);
        if (was == null && !stays && all.size() >= MOST) return;
        BlockState old = was == null ? level.getBlockState(at) : was.old;
        if (stays && was == null) PlayedWatch.remember(level, at);
        boolean[] did = {false};
        PlayedWatch.quietly(() -> did[0] = level.setBlock(at, put, QUIET));
        if (!did[0]) return;
        if (stays && was == null) return;
        if (was == null) order.add(key);
        all.put(key, new Was(old, put, of));
        setDirty();
    }

    // --- it goes away ---

    void tick(ServerLevel level) {
        int n = Math.min(400, Math.max(6, order.size() / 220));
        for (int i = 0; i < n && !order.isEmpty(); i++) {
            int k = level.random.nextInt(order.size());
            long key = order.getLong(k);
            Was was = all.get(key);
            BlockPos at = BlockPos.of(key);
            if (level.getGameTime() - last.getOrDefault(was.of, -1000L) < CALM) continue;
            if (level.hasChunk(at.getX() >> 4, at.getZ() >> 4) && less(level, at, was)) forget(k, key);
        }
    }

    /** @return whether the land there is as it was */
    private boolean less(ServerLevel level, BlockPos at, Was was) {
        BlockState now = level.getBlockState(at);
        if (now != was.put) return true;
        if (now.hasProperty(SnowLayerBlock.LAYERS)) {
            int high = now.getValue(SnowLayerBlock.LAYERS),
                    least = was.old.is(now.getBlock()) ? was.old.getValue(SnowLayerBlock.LAYERS) : 0;
            if (high - 1 > least) {
                BlockState lower = now.setValue(SnowLayerBlock.LAYERS, high - 1);
                PlayedWatch.quietly(() -> level.setBlock(at, lower, QUIET));
                all.put(at.asLong(), new Was(was.old, lower, was.of));
                setDirty();
                return false;
            }
        }
        // the upper half of a plant comes back with the lower one
        if (was.old.getBlock() instanceof DoublePlantBlock
                && all.get(at.below().asLong()) instanceof Was low
                && low.old.is(was.old.getBlock())) return false;
        PlayedWatch.quietly(() -> level.setBlock(at, was.old, QUIET));
        return true;
    }

    /** All of it at once: the game begins anew. */
    static void end(ServerLevel level) {
        Drifts d = of(level);
        for (long key : d.order.toLongArray()) {
            Was was = d.all.get(key);
            BlockPos at = BlockPos.of(key);
            if (was != null && level.getBlockState(at) == was.put) PlayedWatch.quietly(() -> level.setBlock(at, was.old, QUIET));
        }
        d.all.clear();
        d.order.clear();
        d.setDirty();
    }

    private void forget(int k, long key) {
        all.remove(key);
        order.set(k, order.getLong(order.size() - 1));
        order.removeLong(order.size() - 1);
        setDirty();
    }

    // --- in the save ---

    private static Drifts read(CompoundTag tag, HolderLookup.Provider registries) {
        Drifts d = new Drifts();
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        for (Tag t : tag.getList("all", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            var was = new Was(
                    NbtUtils.readBlockState(blocks, c.getCompound("old")),
                    NbtUtils.readBlockState(blocks, c.getCompound("put")),
                    Of.values()[Math.clamp(c.getByte("of"), 0, 3)]);
            for (long key : c.getLongArray("at")) {
                d.all.put(key, was);
                d.order.add(key);
            }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Map<Was, LongArrayList> same = new java.util.HashMap<>();
        all.forEach((key, was) ->
                same.computeIfAbsent(was, k -> new LongArrayList()).add(key.longValue()));
        ListTag list = new ListTag();
        same.forEach((was, at) -> {
            CompoundTag c = new CompoundTag();
            c.put("old", NbtUtils.writeBlockState(was.old));
            c.put("put", NbtUtils.writeBlockState(was.put));
            c.putByte("of", (byte) was.of.ordinal());
            c.putLongArray("at", at.toLongArray());
            list.add(c);
        });
        tag.put("all", list);
        return tag;
    }
}
