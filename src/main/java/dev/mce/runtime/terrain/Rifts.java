package dev.mce.runtime.terrain;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Terrain;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryWorld;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Where the ground is open (D280). It goes on whoever is there, and is on the disk with the world. */
public final class Rifts extends SavedData {
    private static final String NAME = "mce_rifts";
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final List<OpenRift> all = new ArrayList<>();

    private static Rifts get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Rifts::new, Rifts::read), NAME);
    }

    private static Rifts read(CompoundTag tag, HolderLookup.Provider registries) {
        Rifts r = new Rifts();
        for (Tag t : tag.getList("all", Tag.TAG_COMPOUND))
            try {
                r.all.add(OpenRift.load((CompoundTag) t, registries));
            } catch (RuntimeException e) {
                LoggerFactory.getLogger("MCE/Play").error("A rift could not be read", e);
            }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schemaVersion", 1);
        ListTag in = new ListTag();
        all.forEach(r -> in.add(r.save()));
        tag.put("all", in);
        return tag;
    }

    // --- what the story says ---

    /** @return false when there is no ground to open, or it is open already */
    public static boolean open(ServerLevel level, Terrain.Rift what, List<Vec3> way, String where) {
        Rifts r = get(level.getServer());
        String story = StoryWorld.story(where);
        for (OpenRift o : List.copyOf(r.all)) {
            if (!o.what.called().equals(what.called()) || !StoryWorld.story(o.where).equals(story) || !o.what.points().equals(what.points())) continue;
            if (!o.closing) return false;
            r.shut(level.getServer(), o, 0); // it was about to close
        }
        List<OpenRift.Cell> cells = new ArrayList<>();
        for (RiftPlan.Cell c : RiftPlan.of(level, way, what.width(), what.depth(), what.fill())) {
            BlockEntity in = level.getBlockEntity(c.at());
            cells.add(new OpenRift.Cell(
                    c.at(), c.when(), c.floor(), level.getBlockState(c.at()), in == null ? null : in.saveWithFullMetadata(level.registryAccess())));
        }
        if (cells.isEmpty()) return false;
        r.all.add(new OpenRift(what, where, level.dimension(), cells));
        r.setDirty();
        return true;
    }

    /** Those with this name begin to close; without a name all of the story. */
    public static void close(MinecraftServer server, String story, String name, double seconds) {
        Rifts r = get(server);
        for (OpenRift o : r.all) if (!o.closing && is(o, story, name)) r.closes(o, seconds);
    }

    private void closes(OpenRift o, double seconds) {
        o.closing = true;
        o.age = 0;
        o.closes = Math.max(1, (int) Math.round(seconds * 20));
        setDirty();
    }

    private static boolean is(OpenRift o, String story, String name) {
        return StoryWorld.story(o.where).equals(story) && (name.isEmpty() || o.what.called().equals(name));
    }

    /** One of them still opens or closes. */
    public static boolean moves(MinecraftServer server, String story, String name) {
        return get(server).all.stream().anyMatch(o -> is(o, story, name) && (o.closing || o.open < o.cells.size()));
    }

    /** For tests and commands: how many blocks are open. */
    public static int open(MinecraftServer server, String story, String name) {
        return get(server).all.stream().filter(o -> is(o, story, name)).mapToInt(o -> o.open).sum();
    }

    /** A story begins anew: its blocks come back with all the others it has changed. */
    public static void forget(MinecraftServer server, String story) {
        Rifts r = get(server);
        if (r.all.removeIf(o -> StoryWorld.story(o.where).equals(story))) r.setDirty();
    }

    // --- all the time ---

    public static void tick(MinecraftServer server) {
        Rifts r = get(server);
        for (OpenRift o : List.copyOf(r.all)) {
            ServerLevel level = server.getLevel(o.level);
            if (level == null || !near(level, o)) continue; // it waits for somebody to see it
            if (o.closing) r.shut(level, o);
            else if (o.open < o.cells.size()) r.opens(level, o);
            else if (o.what.open() > 0 && ++o.stood >= o.what.open() * 20) r.closes(o, o.what.seconds());
            if (server.getTickCount() % 3 == 0 && !o.what.fell().isEmpty()) falls(level, o);
        }
    }

    private static boolean near(ServerLevel level, OpenRift o) {
        return level.players().stream().anyMatch(p -> o.room.inflate(128).contains(p.position()));
    }

    private void opens(ServerLevel level, OpenRift o) {
        float now = ++o.age / (float) o.ticks();
        int from = o.open;
        while (o.open < o.cells.size() && o.cells.get(o.open).when() <= now) o.open++;
        if (o.age == 1) tell(level, o, "begins");
        if (o.open == from) return;
        BlockState floor = o.what.inside().flatMap(BuiltInRegistries.BLOCK::getOptional).map(Block::defaultBlockState).orElse(AIR);
        Flying sinks = new Flying(o.open - from, true);
        for (OpenRift.Cell c : o.cells.subList(from, o.open)) {
            sinks.add(c.at(), level.getBlockState(c.at()), true);
            put(level, c.at(), c.floor() ? floor : AIR, null, o.where);
        }
        sinks.send(level, o.room.getCenter(), "sink");
        if (o.age % 5 == 0) head(level, o);
        if (o.open == o.cells.size()) tell(level, o, "over");
        setDirty();
    }

    private void shut(ServerLevel level, OpenRift o) {
        float now = 1 - ++o.age / (float) o.closes;
        int from = o.open;
        while (o.open > 0 && o.cells.get(o.open - 1).when() >= now) o.open--;
        if (o.age == 1) tell(level, o, "begins");
        Flying comes = new Flying(from - o.open, false);
        for (OpenRift.Cell c : o.cells.subList(o.open, from)) comes.add(c.at(), c.was(), false);
        comes.send(level, o.room.getCenter(), "climb");
        back(level, o, from);
        if (o.age % 5 == 0 && o.open > 0) head(level, o);
        if (o.open == 0) {
            tell(level, o, "over");
            all.remove(o);
        }
        setDirty();
    }

    /** At once. */
    private void shut(MinecraftServer server, OpenRift o, int to) {
        ServerLevel level = server.getLevel(o.level);
        int from = o.open;
        o.open = to;
        if (level != null) back(level, o, from);
        all.remove(o);
        setDirty();
    }

    /** From below, so that whoever is in it is lifted and not buried. */
    private static void back(ServerLevel level, OpenRift o, int from) {
        List<OpenRift.Cell> now = new ArrayList<>(o.cells.subList(o.open, from));
        now.sort(java.util.Comparator.comparingInt(c -> c.at().getY()));
        for (OpenRift.Cell c : now) put(level, c.at(), c.was(), c.inside(), o.where);
        if (!now.isEmpty()) Unstick.from(level, o.room);
    }

    private static void put(ServerLevel level, BlockPos at, BlockState s, CompoundTag inside, String where) {
        MceServices.get().progress().world().change(level, at, where, () -> {
            Clearable.tryClear(level.getBlockEntity(at)); // else a chest throws everything out
            level.setBlock(at, s, QUIET);
            BlockEntity holder = inside == null ? null : level.getBlockEntity(at);
            if (holder == null) return;
            holder.loadWithComponents(inside, level.registryAccess());
            holder.setChanged();
            level.sendBlockUpdated(at, s, s, Block.UPDATE_CLIENTS);
        });
    }

    /** Where it runs on just now: there it roars and shakes. */
    private static void head(ServerLevel level, OpenRift o) {
        OpenRift.Cell c = o.cells.get(Math.clamp(o.open, 0, o.cells.size() - 1));
        JsonObject j = new JsonObject();
        j.add("head", vec(c.at().getCenter()));
        Flying.near(level, o.room.getCenter(), "rift", j);
    }

    private static void tell(ServerLevel level, OpenRift o, String what) {
        JsonObject j = new JsonObject();
        j.add(what, vec(o.cells.get(what.equals("begins") == !o.closing ? 0 : o.cells.size() - 1).at().getCenter()));
        Flying.near(level, o.room.getCenter(), "rift", j);
    }

    private static JsonArray vec(Vec3 v) {
        JsonArray a = new JsonArray();
        a.add(v.x);
        a.add(v.y);
        a.add(v.z);
        return a;
    }

    private static void falls(ServerLevel level, OpenRift o) {
        for (ServerPlayer p : List.copyOf(level.players())) {
            boolean in = !p.isSpectator() && !p.getAbilities().flying && p.isAlive() && o.holds(p.blockPosition());
            if (!in) o.in.remove(p.getUUID());
            else if (o.in.add(p.getUUID())) Actions.run(p, o.what.fell(), o.where);
        }
    }
}
