package dev.mce.runtime.save;

import dev.mce.MceServices;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/**
 * What playing has changed in a world besides what a story does (D290): opened doors, emptied chests, holes, whoever was
 * killed. An author tests in the world they build, and a game given to others has to begin as it was meant. Only the first
 * state of everything is kept; {@link PlayedWatch} says when somebody plays and when somebody builds.
 */
public final class Played extends SavedData {
    private static final String NAME = "mce_played";
    static final int MOST = 200_000, BEINGS = 4_000;
    /** Nothing falls and no neighbour hears of it: the neighbours come back as well. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** @param hand a player has broken it or put something there, which may also be how somebody builds */
    public record Was(BlockState state, CompoundTag inside, boolean hand) {}

    /** Somebody or something that is no more, or not as it was. */
    private record Lost(ResourceKey<Level> in, CompoundTag tag) {
        Vec3 at() {
            ListTag p = tag.getList("Pos", Tag.TAG_DOUBLE);
            return new Vec3(p.getDouble(0), p.getDouble(1), p.getDouble(2));
        }
    }

    private final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Was>> blocks = new HashMap<>();
    private final Map<UUID, Lost> lost = new HashMap<>();
    /** What players have put up: boats, pictures, stands. */
    private final Set<UUID> made = new HashSet<>();
    /** Of these some still have to go or to come, as soon as their land is loaded. */
    private final Set<UUID> going = new HashSet<>();
    private final Map<UUID, Lost> coming = new HashMap<>();
    private int size;

    public static Played get(MinecraftServer server) {
        return server.overworld()
                .getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(Played::new, Played::load), NAME);
    }

    // --- what happens ---

    boolean has(ResourceKey<Level> level, BlockPos pos) {
        var in = blocks.get(level);
        return in != null && in.containsKey(pos.asLong());
    }

    /** How it is now, if nothing is known of it yet. */
    void first(ServerLevel level, BlockPos pos, BlockState state, BlockEntity holder) {
        if (size >= MOST || has(level.dimension(), pos)) return;
        CompoundTag inside = holder == null ? null : holder.saveWithFullMetadata(level.registryAccess());
        // a story has changed it before, then it began as it was before the story
        Was before = MceServices.get().progress().world().before(level, pos, state);
        put(level.dimension(), pos.asLong(), before != null ? before : new Was(state, inside, false));
        setDirty();
    }

    private void put(ResourceKey<Level> level, long pos, Was w) {
        if (blocks.computeIfAbsent(level, k -> new Long2ObjectOpenHashMap<>()).put(pos, w) == null) size++;
    }

    void byHand(ResourceKey<Level> level, BlockPos pos) {
        var in = blocks.get(level);
        Was w = in == null ? null : in.get(pos.asLong());
        if (w == null || w.hand) return;
        in.put(pos.asLong(), new Was(w.state, w.inside, true));
        setDirty();
    }

    /** The author has built here: from now on this is how it is meant. */
    void meant(ResourceKey<Level> level, BlockPos pos) {
        var in = blocks.get(level);
        if (in == null || in.remove(pos.asLong()) == null) return;
        size--;
        setDirty();
    }

    /** It dies, or a player does something with it. */
    void first(Entity e, CompoundTag tag) {
        if (made.contains(e.getUUID()) || lost.size() >= BEINGS) return;
        if (lost.putIfAbsent(e.getUUID(), new Lost(e.level().dimension(), tag)) == null) setDirty();
    }

    void meant(Entity e) {
        if (lost.remove(e.getUUID()) != null | made.remove(e.getUUID())) setDirty();
    }

    void made(Entity e) {
        if (made.size() < BEINGS && made.add(e.getUUID())) setDirty();
    }

    /** It is not in the world any more; what was made while playing needs no second look. */
    void left(Entity e) {
        if (made.remove(e.getUUID())) setDirty();
    }

    // --- how much there is ---

    public int blocks(boolean hand) {
        int n = 0;
        for (var in : blocks.values()) for (Was w : in.values()) if (w.hand == hand) n++;
        return n;
    }

    public int beings() {
        return lost.size() + made.size();
    }

    public boolean full() {
        return size >= MOST;
    }

    /** It stays as it is now. */
    void keep() {
        blocks.clear();
        size = 0;
        lost.clear();
        made.clear();
        setDirty();
    }

    // --- back ---

    /** @param hands also what was broken and placed by hand */
    void back(MinecraftServer server, boolean hands) {
        blocks.forEach((key, in) -> {
            ServerLevel level = server.getLevel(key);
            if (level == null) return;
            // from below, so that whatever stands on something finds it there
            in.long2ObjectEntrySet().stream()
                    .filter(e -> hands || !e.getValue().hand)
                    .sorted(java.util.Comparator.comparingInt(e -> BlockPos.getY(e.getLongKey())))
                    .forEach(e -> set(level, BlockPos.of(e.getLongKey()), e.getValue()));
        });
        blocks.clear();
        size = 0;
        going.addAll(made);
        made.clear();
        coming.putAll(lost);
        lost.clear();
        for (ServerLevel level : server.getAllLevels())
            for (UUID id : List.copyOf(going)) if (level.getEntity(id) != null) level.getEntity(id).discard();
        resume(server);
        setDirty();
    }

    private static void set(ServerLevel level, BlockPos pos, Was w) {
        BlockEntity now = level.getBlockEntity(pos);
        if (level.getBlockState(pos) != w.state) {
            Clearable.tryClear(now); // else a chest throws everything out
            level.setBlock(pos, w.state, QUIET);
        }
        BlockEntity holder = level.getBlockEntity(pos);
        if (holder == null || w.inside == null) return;
        Clearable.tryClear(holder);
        holder.loadWithComponents(w.inside, level.registryAccess());
        holder.setChanged();
        level.sendBlockUpdated(pos, w.state, w.state, Block.UPDATE_CLIENTS);
    }

    /** Whoever still has to come does so where the land is loaded; the game may have been left before. */
    void resume(MinecraftServer server) {
        for (UUID id : List.copyOf(coming.keySet())) {
            Lost l = coming.get(id);
            ServerLevel level = server.getLevel(l.in);
            if (level == null) {
                coming.remove(id);
                continue;
            }
            Vec3 at = l.at();
            MceServices.get()
                    .npcs()
                    .reach()
                    .then(List.of(new dev.mce.runtime.npc.Reach.Spot(level, at)), () -> comes(server, level, id));
        }
    }

    private void comes(MinecraftServer server, ServerLevel level, UUID id) {
        Lost l = coming.remove(id);
        if (l == null) return;
        setDirty();
        for (ServerLevel other : server.getAllLevels()) if (other.getEntity(id) != null) other.getEntity(id).discard();
        Entity e = EntityType.loadEntityRecursive(l.tag.copy(), level, x -> x);
        if (e != null) level.tryAddFreshEntityWithPassengers(e);
    }

    /** True: a player has put it up before the game began anew. */
    boolean goes(Entity e) {
        if (!going.remove(e.getUUID())) return false;
        setDirty();
        return true;
    }

    // --- the file ---

    private static Played load(CompoundTag tag, HolderLookup.Provider registries) {
        Played out = new Played();
        var of = registries.lookupOrThrow(Registries.BLOCK);
        for (String name : tag.getCompound("blocks").getAllKeys()) {
            CompoundTag in = tag.getCompound("blocks").getCompound(name);
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id == null) continue;
            ListTag palette = in.getList("palette", Tag.TAG_COMPOUND);
            BlockState[] states = new BlockState[palette.size()];
            for (int i = 0; i < states.length; i++) states[i] = NbtUtils.readBlockState(of, palette.getCompound(i));
            long[] at = in.getLongArray("at");
            int[] is = in.getIntArray("is");
            byte[] hand = in.getByteArray("hand");
            CompoundTag inside = in.getCompound("inside");
            for (int i = 0; i < at.length && i < is.length && i < hand.length; i++) {
                String key = Integer.toString(i);
                CompoundTag holds = inside.contains(key) ? inside.getCompound(key) : null;
                out.put(ResourceKey.create(Registries.DIMENSION, id), at[i], new Was(states[is[i]], holds, hand[i] != 0));
            }
        }
        lost(tag.getList("lost", Tag.TAG_COMPOUND), out.lost);
        lost(tag.getList("coming", Tag.TAG_COMPOUND), out.coming);
        ids(tag.getList("made", Tag.TAG_INT_ARRAY), out.made);
        ids(tag.getList("going", Tag.TAG_INT_ARRAY), out.going);
        return out;
    }

    private static void lost(ListTag from, Map<UUID, Lost> to) {
        for (Tag t : from) {
            CompoundTag c = (CompoundTag) t;
            ResourceLocation in = ResourceLocation.tryParse(c.getString("in"));
            if (in != null)
                to.put(c.getUUID("who"), new Lost(ResourceKey.create(Registries.DIMENSION, in), c.getCompound("is")));
        }
    }

    private static ListTag lost(Map<UUID, Lost> from) {
        ListTag out = new ListTag();
        from.forEach((id, l) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("who", id);
            c.putString("in", l.in.location().toString());
            c.put("is", l.tag);
            out.add(c);
        });
        return out;
    }

    private static void ids(ListTag from, Set<UUID> to) {
        for (Tag t : from) to.add(NbtUtils.loadUUID(t));
    }

    private static ListTag ids(Set<UUID> from) {
        ListTag out = new ListTag();
        from.forEach(id -> out.add(NbtUtils.createUUID(id)));
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schemaVersion", 1);
        CompoundTag all = new CompoundTag();
        blocks.forEach((key, in) -> {
            Map<BlockState, Integer> index = new HashMap<>();
            ListTag palette = new ListTag();
            long[] at = new long[in.size()];
            int[] is = new int[at.length];
            byte[] hand = new byte[at.length];
            CompoundTag inside = new CompoundTag();
            int i = 0;
            for (var e : in.long2ObjectEntrySet()) {
                Was w = e.getValue();
                at[i] = e.getLongKey();
                is[i] = index.computeIfAbsent(w.state, s -> {
                    palette.add(NbtUtils.writeBlockState(s));
                    return palette.size() - 1;
                });
                hand[i] = (byte) (w.hand ? 1 : 0);
                if (w.inside != null) inside.put(Integer.toString(i), w.inside);
                i++;
            }
            CompoundTag one = new CompoundTag();
            one.put("palette", palette);
            one.putLongArray("at", at);
            one.putIntArray("is", is);
            one.putByteArray("hand", hand);
            one.put("inside", inside);
            all.put(key.location().toString(), one);
        });
        tag.put("blocks", all);
        tag.put("lost", lost(lost));
        tag.put("coming", lost(coming));
        tag.put("made", ids(made));
        tag.put("going", ids(going));
        return tag;
    }
}
