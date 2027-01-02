package dev.mce.runtime.scene;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.LoggerFactory;

/**
 * Blocks that are in the air now, on the disk as well: after a crash they come back to where they stood (D276). What is
 * here is written at once, before the first of them leaves the world.
 */
final class CarriedStore extends SavedData {
    private static final String NAME = "mce_carried";

    /** @param inside what a chest or a sign holds, or null */
    record Cell(BlockPos pos, BlockState state, CompoundTag inside) {}

    /** @param hung pictures and frames on it */
    record Load(ResourceKey<net.minecraft.world.level.Level> level, List<Cell> cells, List<CompoundTag> hung) {}

    private final List<Load> loads = new ArrayList<>();

    static CarriedStore get(MinecraftServer server) {
        return server.overworld()
                .getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(CarriedStore::new, CarriedStore::load), NAME);
    }

    void add(MinecraftServer server, Load load) {
        loads.add(load);
        now(server);
    }

    void remove(MinecraftServer server, Load load) {
        loads.removeIf(l -> l == load);
        now(server);
    }

    private void now(MinecraftServer server) {
        setDirty();
        server.overworld().getDataStorage().save();
    }

    /** The game was broken off while something was in the air. */
    static void afterCrash(MinecraftServer server) {
        CarriedStore s = get(server);
        for (Load l : List.copyOf(s.loads)) {
            ServerLevel level = server.getLevel(l.level);
            LoggerFactory.getLogger("MCE/Scene").warn("{} blocks of a broken off scene come back", l.cells.size());
            if (level != null) CarriedLand.put(level, l, true);
            s.loads.remove(l);
        }
        s.setDirty();
    }

    private static CarriedStore load(CompoundTag tag, HolderLookup.Provider registries) {
        CarriedStore s = new CarriedStore();
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        for (Tag t : tag.getList("loads", Tag.TAG_COMPOUND)) {
            CompoundTag l = (CompoundTag) t;
            List<BlockState> states = new ArrayList<>();
            for (Tag p : l.getList("palette", Tag.TAG_COMPOUND))
                states.add(NbtUtils.readBlockState(blocks, (CompoundTag) p));
            int[] of = l.getIntArray("states");
            long[] at = l.getLongArray("at");
            CompoundTag inside = l.getCompound("inside");
            List<Cell> cells = new ArrayList<>();
            for (int i = 0; i < at.length && i < of.length; i++) {
                String key = Integer.toString(i);
                cells.add(new Cell(
                        BlockPos.of(at[i]),
                        states.get(of[i]),
                        inside.contains(key) ? inside.getCompound(key) : null));
            }
            List<CompoundTag> hung = new ArrayList<>();
            for (Tag h : l.getList("hung", Tag.TAG_COMPOUND)) hung.add((CompoundTag) h);
            s.loads.add(new Load(
                    ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(l.getString("level"))),
                    cells,
                    hung));
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schemaVersion", 1);
        ListTag all = new ListTag();
        for (Load l : loads) {
            CompoundTag o = new CompoundTag();
            o.putString("level", l.level.location().toString());
            List<BlockState> states = new ArrayList<>();
            var index = new java.util.HashMap<BlockState, Integer>();
            int[] of = new int[l.cells.size()];
            long[] at = new long[of.length];
            CompoundTag inside = new CompoundTag();
            for (int i = 0; i < of.length; i++) {
                Cell c = l.cells.get(i);
                of[i] = index.computeIfAbsent(c.state, s -> {
                    states.add(s);
                    return states.size() - 1;
                });
                at[i] = c.pos.asLong();
                if (c.inside != null) inside.put(Integer.toString(i), c.inside);
            }
            ListTag palette = new ListTag(), hung = new ListTag();
            states.forEach(s -> palette.add(NbtUtils.writeBlockState(s)));
            hung.addAll(l.hung);
            o.put("palette", palette);
            o.putIntArray("states", of);
            o.putLongArray("at", at);
            o.put("inside", inside);
            o.put("hung", hung);
            all.add(o);
        }
        tag.put("loads", all);
        return tag;
    }
}
