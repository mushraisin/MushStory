package dev.mce.runtime.terrain;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Terrain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** One place where the ground is open, or opens, or closes (D280). */
final class OpenRift {
    /** @param was what stood there, to close it again */
    record Cell(BlockPos at, float when, boolean floor, BlockState was, CompoundTag inside) {}

    final Terrain.Rift what;
    final String where;
    final ResourceKey<Level> level;
    final List<Cell> cells;
    /** So many of the cells are open now. */
    int open;
    /** Ticks since it began to open or to close. */
    int age;
    /** Ticks it has stood open. */
    int stood;

    boolean closing;
    /** Ticks the closing takes. */
    int closes;

    /** Who has fallen in and is still there. */
    final Set<UUID> in = new HashSet<>();
    private final Map<Long, Integer> rim = new HashMap<>();
    final AABB room;

    OpenRift(Terrain.Rift what, String where, ResourceKey<Level> level, List<Cell> cells) {
        this.what = what;
        this.where = where;
        this.level = level;
        this.cells = cells;
        BlockPos low = cells.getFirst().at, high = low;
        for (Cell c : cells) {
            low = BlockPos.min(low, c.at);
            high = BlockPos.max(high, c.at);
            if (!Surface.tree(c.was) && !c.was.canBeReplaced()) rim.merge(key(c.at), c.at.getY(), Math::max);
        }
        room = AABB.encapsulatingFullBlocks(low, high);
    }

    private static long key(BlockPos at) {
        return BlockPos.asLong(at.getX(), 0, at.getZ());
    }

    /** Somebody is deeper in it than one jumps out of. */
    boolean holds(BlockPos feet) {
        Integer top = rim.get(key(feet));
        return top != null && feet.getY() < top - 1 && feet.getY() >= room.minY - 1;
    }

    int ticks() {
        return Math.max(1, (int) Math.round(what.seconds() * 20));
    }

    CompoundTag save() {
        CompoundTag o = new CompoundTag();
        o.putString("what", Action.CODEC.encodeStart(JsonOps.INSTANCE, what).getOrThrow().toString());
        o.putString("where", where);
        o.putString("level", level.location().toString());
        o.putInt("open", open);
        o.putInt("age", age);
        o.putInt("stood", stood);
        o.putBoolean("closing", closing);
        o.putInt("closes", closes);
        List<BlockState> states = new ArrayList<>();
        Map<BlockState, Integer> index = new HashMap<>();
        int n = cells.size();
        int[] of = new int[n], when = new int[n];
        long[] at = new long[n];
        CompoundTag inside = new CompoundTag();
        for (int i = 0; i < n; i++) {
            Cell c = cells.get(i);
            of[i] = index.computeIfAbsent(c.was, s -> {
                states.add(s);
                return states.size() - 1;
            });
            when[i] = Math.round(c.when * 100000) * (c.floor ? -1 : 1);
            at[i] = c.at.asLong();
            if (c.inside != null) inside.put(Integer.toString(i), c.inside);
        }
        ListTag palette = new ListTag();
        states.forEach(s -> palette.add(NbtUtils.writeBlockState(s)));
        o.put("palette", palette);
        o.putIntArray("states", of);
        o.putIntArray("when", when);
        o.putLongArray("at", at);
        o.put("inside", inside);
        return o;
    }

    static OpenRift load(CompoundTag o, HolderLookup.Provider registries) {
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        List<BlockState> states = new ArrayList<>();
        for (Tag p : o.getList("palette", Tag.TAG_COMPOUND)) states.add(NbtUtils.readBlockState(blocks, (CompoundTag) p));
        int[] of = o.getIntArray("states"), when = o.getIntArray("when");
        long[] at = o.getLongArray("at");
        CompoundTag inside = o.getCompound("inside");
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < at.length; i++) {
            String key = Integer.toString(i);
            cells.add(new Cell(
                    BlockPos.of(at[i]), Math.abs(when[i]) / 100000f, when[i] < 0, states.get(of[i]), inside.contains(key) ? inside.getCompound(key) : null));
        }
        var what = (Terrain.Rift) Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(o.getString("what"))).getOrThrow();
        OpenRift r = new OpenRift(what, o.getString("where"), ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(o.getString("level"))), cells);
        r.open = o.getInt("open");
        r.age = o.getInt("age");
        r.stood = o.getInt("stood");
        r.closing = o.getBoolean("closing");
        r.closes = o.getInt("closes");
        return r;
    }
}
