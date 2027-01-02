package dev.mce.runtime.power;

import dev.mce.MceServices;
import dev.mce.data.model.Loose;
import dev.mce.runtime.save.PlayedWatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The blocks of a thing that came loose, as they stood: what was there, and what was built for it. */
final class LooseBlocks {
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    /** @param was what stood there, {@code is} what the thing is made of */
    private record Cell(BlockPos pos, BlockState was, CompoundTag inside, BlockState is) {}

    private final List<Cell> cells = new ArrayList<>();

    private LooseBlocks() {}

    /** @param of what it is built of where nothing stands, or null */
    static LooseBlocks look(ServerLevel level, Vec3 a, Vec3 b, BlockState of) {
        LooseBlocks out = new LooseBlocks();
        BlockPos from = BlockPos.containing(a), to = BlockPos.containing(b);
        int most = Loose.WIDEST - 1;
        to = new BlockPos(
                Math.clamp(to.getX(), from.getX() - most, from.getX() + most),
                Math.clamp(to.getY(), from.getY() - most, from.getY() + most),
                Math.clamp(to.getZ(), from.getZ() - most, from.getZ() + most));
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            BlockState s = level.getBlockState(p);
            boolean empty = s.isAir() || !s.getFluidState().isEmpty() && s.getCollisionShape(level, p).isEmpty();
            if (empty && of == null || !empty && s.getDestroySpeed(level, p) < 0) continue; // bedrock stays
            BlockEntity in = level.getBlockEntity(p);
            out.cells.add(new Cell(p.immutable(), s, in == null ? null : in.saveWithFullMetadata(level.registryAccess()), empty ? of : s));
        }
        return out;
    }

    List<BlockPos> solid() {
        return cells.stream().map(Cell::pos).toList();
    }

    AABB room() {
        AABB a = new AABB(cells.getFirst().pos);
        for (Cell c : cells) a = a.minmax(new AABB(c.pos));
        return a;
    }

    BlockState state(RandomSource random) {
        return cells.get(random.nextInt(cells.size())).is;
    }

    /** All of it that shines as one lamp: which block, how many and their middle; null when nothing does. */
    Shines shines() {
        List<Cell> all = cells.stream().filter(c -> c.is.getLightEmission() > 3).toList();
        if (all.isEmpty()) return null;
        Vec3 sum = Vec3.ZERO;
        for (Cell c : all) sum = sum.add(c.pos.getCenter());
        return new Shines(all.stream().map(Cell::is).max(java.util.Comparator.comparingInt(BlockState::getLightEmission)).orElseThrow(), all.size(), sum.scale(1.0 / all.size()));
    }

    record Shines(BlockState block, int many, Vec3 at) {}

    /** What is missing of it is built. */
    void stands(ServerLevel level) {
        PlayedWatch.quietly(() -> cells.forEach(c -> {
            if (c.is != c.was) level.setBlock(c.pos, c.is, QUIET);
        }));
    }

    /** All is as it was; whatever a player has put there meanwhile makes room. */
    void back(ServerLevel level) {
        PlayedWatch.quietly(() -> {
            for (Cell c : cells) {
                Clearable.tryClear(level.getBlockEntity(c.pos));
                level.setBlock(c.pos, c.was, QUIET);
                BlockEntity now = c.inside == null ? null : level.getBlockEntity(c.pos);
                if (now != null) now.loadWithComponents(c.inside, level.registryAccess());
            }
        });
        for (Cell c : cells) level.sendBlockUpdated(c.pos, c.was, c.was, Block.UPDATE_CLIENTS);
    }

    /** The story has taken them away for good: remembered like all it changes. */
    void gone(ServerLevel level, String where) {
        var world = MceServices.get().progress().world();
        for (Cell c : cells)
            if (c.is == c.was) world.change(level, c.pos, where, () -> {
                Clearable.tryClear(level.getBlockEntity(c.pos));
                level.setBlock(c.pos, Blocks.AIR.defaultBlockState(), QUIET);
            });
    }

    // --- on the disk ---

    CompoundTag save() {
        CompoundTag out = new CompoundTag();
        Map<BlockState, Integer> index = new HashMap<>();
        ListTag states = new ListTag(), inside = new ListTag();
        int[] at = new int[cells.size() * 5];
        int i = 0;
        for (Cell c : cells) {
            at[i++] = c.pos.getX();
            at[i++] = c.pos.getY();
            at[i++] = c.pos.getZ();
            for (BlockState s : new BlockState[] {c.was, c.is})
                at[i++] = index.computeIfAbsent(s, x -> {
                    states.add(NbtUtils.writeBlockState(x));
                    return states.size() - 1;
                });
            inside.add(c.inside == null ? new CompoundTag() : c.inside);
        }
        out.putIntArray("cells", at);
        out.put("states", states);
        out.put("inside", inside);
        return out;
    }

    /** Null when there is nothing. */
    static LooseBlocks load(ServerLevel level, CompoundTag from) {
        int[] at = from.getIntArray("cells");
        if (at.length == 0) return null;
        LooseBlocks out = new LooseBlocks();
        List<BlockState> states = new ArrayList<>();
        for (Tag t : from.getList("states", Tag.TAG_COMPOUND)) states.add(NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), (CompoundTag) t));
        ListTag inside = from.getList("inside", Tag.TAG_COMPOUND);
        for (int i = 0, n = 0; i + 4 < at.length; i += 5, n++) {
            CompoundTag in = inside.getCompound(n);
            out.cells.add(new Cell(new BlockPos(at[i], at[i + 1], at[i + 2]), states.get(at[i + 3]), in.isEmpty() ? null : in, states.get(at[i + 4])));
        }
        return out;
    }
}
