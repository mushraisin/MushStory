package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.save.Played;
import dev.mce.runtime.save.PlayedWatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * What a story has changed in the world, so that it can begin anew (D65): blocks and doors it touched
 * and characters it sent somewhere. A block somebody else has changed since is left as it is.
 */
public final class StoryWorld {
    private static final Pattern STORY = Pattern.compile("([a-z0-9_.-]+):");

    /** {@code inside} is what a chest or a sign held, as text. */
    private record Was(String story, BlockState before, String inside, BlockState after) {}

    private record Stood(String story, Vec3 at, boolean back) {}

    private final Map<GlobalPos, Was> blocks = new HashMap<>();
    /** A character who has left the world. */
    private record Gone(String story, ResourceLocation npc, ResourceKey<Level> in, Vec3 at, float yaw) {}

    private final Map<UUID, Stood> npcs = new HashMap<>();
    private final List<Gone> gone = new ArrayList<>();
    private final StoryLeft left = new StoryLeft();
    private boolean dirty;

    /** The story of a place such as {@code trigger demo:gate}. */
    public static String story(String where) {
        Matcher m = STORY.matcher(where);
        return m.find() ? m.group(1) : "";
    }

    /** Runs a change of a block and remembers what was there before the first one. */
    public void change(ServerLevel level, BlockPos pos, String where, Runnable change) {
        GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
        BlockState before = level.getBlockState(pos);
        BlockEntity holder = level.getBlockEntity(pos);
        String inside = holder == null
                ? ""
                : holder.saveWithFullMetadata(level.registryAccess()).toString();
        PlayedWatch.story(at.pos(), change);
        BlockState after = level.getBlockState(pos);
        if (before == after) return;
        Was was = blocks.get(at);
        // the player has built something else there meanwhile: that is what must come back
        boolean first = was == null || was.after != before;
        blocks.put(
                at,
                first
                        ? new Was(story(where), before, inside, after)
                        : new Was(was.story, was.before, was.inside, after));
        dirty = true;
    }

    /** What stood there before a story has made it what it is now, or null. */
    public Played.Was before(ServerLevel level, BlockPos pos, BlockState now) {
        Was w = blocks.get(GlobalPos.of(level.dimension(), pos));
        if (w == null || w.after != now) return null;
        try {
            return new Played.Was(w.before, w.inside.isEmpty() ? null : TagParser.parseTag(w.inside), false);
        } catch (CommandSyntaxException e) {
            return new Played.Was(w.before, null, false);
        }
    }

    /** All stories that have changed something here, also those that are gone. */
    public Set<String> stories() {
        Set<String> out = new HashSet<>(left.stories());
        blocks.values().forEach(w -> out.add(w.story));
        npcs.values().forEach(s -> out.add(s.story));
        gone.forEach(g -> out.add(g.story));
        return out;
    }

    /** Where characters stood before a story has sent them away. */
    public Map<UUID, Vec3> stood() {
        Map<UUID, Vec3> out = new HashMap<>();
        npcs.forEach((id, s) -> out.put(id, s.at));
        return out;
    }

    public int people() {
        return npcs.size() + gone.size();
    }

    public int things() {
        return left.count();
    }

    /** All stories have been put back and every character is a new one. */
    public void begun() {
        npcs.clear();
        gone.clear();
        blocks.clear();
        dirty = true;
    }

    public int changed() {
        return blocks.size();
    }

    /** How it is now is how it is meant: nothing of it comes back any more. */
    public void keep() {
        clear();
        dirty = true;
    }

    /** A story has put it there, so it was not here in the beginning. */
    public boolean made(Entity thing) {
        return left.ours(thing);
    }

    /** An author has given this character a place, whatever a story had done with it. */
    public void placed(ResourceLocation npc) {
        dirty |= gone.removeIf(g -> g.npc.equals(npc));
    }

    /** Some of the blocks become again what they were. */
    public void undo(ServerLevel level, java.util.Collection<BlockPos> which) {
        for (BlockPos pos : which) {
            GlobalPos at = GlobalPos.of(level.dimension(), pos);
            Was w = blocks.get(at);
            if (w == null || level.getBlockState(pos) != w.after) continue;
            put(level, pos, w);
            blocks.remove(at);
        }
        dirty = true;
    }

    /** A lamp that has no switch goes out or shines again. */
    public void lamp(ServerLevel level, BlockPos pos, String where, boolean off) {
        left.lamp(level, pos, story(where), off);
        dirty = true;
    }

    /** Somebody has put this there. */
    public void lies(Entity thing, String where) {
        left.lies(thing, story(where));
        dirty = true;
    }

    /** Before somebody takes what an author has put there, or what is in it. */
    public void takes(Entity thing, String where) {
        left.takes(thing, story(where));
        dirty = true;
    }

    /** Somebody takes it away. */
    public void taken(Entity thing) {
        left.taken(thing);
        dirty = true;
    }

    /** The player has come into the world where they are now. */
    public void tell(ServerPlayer p) {
        left.tell(p);
    }

    /** Before a character leaves the place it was put at. */
    public void leaves(NpcEntity npc) {
        if (left.ours(npc)) return; // it goes anyway
        npc.npcId().ifPresent(id -> leaves(npc.getUUID(), id, npc.home()));
    }

    /** The same for one who may be far from everybody; {@code home} is where a new beginning takes it. */
    public void leaves(UUID who, ResourceLocation npc, Vec3 home) {
        if (npcs.putIfAbsent(who, new Stood(npc.getNamespace(), home, false)) == null) dirty = true;
    }

    /** A character leaves the world; one whom a story has put there does not come back. */
    public void goes(UUID who, ResourceLocation npc, ResourceKey<Level> in, Vec3 at, float yaw, String where) {
        dirty = true;
        if (left.forget(who)) return;
        Stood s = npcs.remove(who);
        gone.add(new Gone(story(where), npc, in, s == null ? at : s.at, yaw));
    }

    private void comeBack(MinecraftServer server, String story) {
        for (Gone g : List.copyOf(gone)) {
            ServerLevel level = server.getLevel(g.in);
            if (!g.story.equals(story)) continue;
            gone.remove(g);
            if (level == null) continue;
            level.getChunkAt(BlockPos.containing(g.at));
            MceServices.get().npcs().spawn(level, g.npc, g.at, g.yaw);
        }
    }

    public void restore(MinecraftServer server, String story) {
        dev.mce.runtime.scene.Movers.forget(server, story);
        dev.mce.runtime.terrain.Rifts.forget(server, story);
        dev.mce.runtime.power.Powers.forget(server, story);
        comeBack(server, story);
        blocks.entrySet().removeIf(e -> {
            Was w = e.getValue();
            if (!w.story.equals(story)) return false;
            ServerLevel level = server.getLevel(e.getKey().dimension());
            BlockPos pos = e.getKey().pos();
            if (level != null && level.getBlockState(pos) == w.after) put(level, pos, w);
            return true;
        });
        left.restore(server, story);
        npcs.replaceAll((id, s) -> s.story.equals(story) ? new Stood(s.story, s.at, true) : s);
        for (ServerLevel level : server.getAllLevels())
            for (UUID id : java.util.List.copyOf(npcs.keySet()))
                if (level.getEntity(id) instanceof NpcEntity npc) back(npc);
        Set<UUID> all = new HashSet<>(npcs.keySet());
        all.addAll(left.things());
        NpcPlaces.wake(server, all);
        NpcPlaces.alive(server, story);
        dirty = true;
    }

    /** A chest that a scene has brought here: what is in it is in the one that comes back as well. */
    public static final String LANDED = "mce_landed";

    private static void put(ServerLevel level, BlockPos pos, Was w) {
        PlayedWatch.quietly(() -> put(level, pos, w, level.getBlockEntity(pos)));
    }

    private static void put(ServerLevel level, BlockPos pos, Was w, BlockEntity now) {
        if (now != null && now.getPersistentData().getBoolean(LANDED)) net.minecraft.world.Clearable.tryClear(now);
        level.setBlock(pos, w.before, Block.UPDATE_ALL);
        BlockEntity holder = level.getBlockEntity(pos);
        if (holder == null || w.inside.isEmpty()) return;
        try {
            CompoundTag tag = TagParser.parseTag(w.inside);
            holder.loadWithComponents(tag, level.registryAccess());
            holder.setChanged();
        } catch (CommandSyntaxException e) {
            // it stands there, only empty
        }
    }

    private void back(NpcEntity npc) {
        Stood s = npcs.get(npc.getUUID());
        if (s == null || !s.back) return;
        npcs.remove(npc.getUUID());
        npc.motion().cancelLead();
        npc.stopAnimation();
        npc.returns();
        npc.setHome(s.at);
        npc.teleportTo(s.at.x, s.at.y, s.at.z);
        dirty = true;
    }

    /** One who was far away when the story began anew goes back as soon as they are seen. */
    public void onJoin(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide() && left.joins(e.getEntity())) {
            e.setCanceled(true);
            return;
        }
        if (npcs.isEmpty() || !(e.getEntity() instanceof NpcEntity npc)) return;
        if (e.getLevel() instanceof ServerLevel level && npcs.containsKey(npc.getUUID()))
            level.getServer().execute(() -> back(npc));
    }

    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    /** Goes to another moment (D189): blocks, lamps and things that were put there since. Characters go back on their own. */
    void back(MinecraftServer server, JsonObject to) {
        Map<GlobalPos, Was> had = new HashMap<>(blocks);
        StoryLeft was = left.copy();
        clear();
        load(to);
        had.forEach((at, w) -> {
            Was then = blocks.get(at);
            ServerLevel level = server.getLevel(at.dimension());
            if (level == null || level.getBlockState(at.pos()) != w.after) return;
            if (then == null) put(level, at.pos(), w);
            else if (then.after != w.after) level.setBlock(at.pos(), then.after, Block.UPDATE_ALL);
        });
        blocks.forEach((at, w) -> {
            ServerLevel level = had.containsKey(at) ? null : server.getLevel(at.dimension());
            if (level != null && level.getBlockState(at.pos()) == w.before) level.setBlock(at.pos(), w.after, Block.UPDATE_ALL);
        });
        left.back(server, was);
        NpcPlaces.wake(server, left.things());
        dirty = true;
    }

    void clear() {
        blocks.clear();
        left.clear();
        npcs.clear();
        gone.clear();
    }

    JsonObject save() {
        JsonArray all = new JsonArray(), who = new JsonArray();
        blocks.forEach((at, w) -> {
            JsonObject o = new JsonObject();
            o.addProperty("story", w.story);
            o.add("at", GlobalPos.CODEC.encodeStart(JsonOps.INSTANCE, at).getOrThrow());
            o.add(
                    "before",
                    BlockState.CODEC.encodeStart(JsonOps.INSTANCE, w.before).getOrThrow());
            o.add(
                    "after",
                    BlockState.CODEC.encodeStart(JsonOps.INSTANCE, w.after).getOrThrow());
            if (!w.inside.isEmpty()) o.addProperty("inside", w.inside);
            all.add(o);
        });
        npcs.forEach((id, s) -> {
            JsonObject o = new JsonObject();
            o.addProperty("story", s.story);
            o.addProperty("id", id.toString());
            o.add("at", Vec3.CODEC.encodeStart(JsonOps.INSTANCE, s.at).getOrThrow());
            o.addProperty("back", s.back);
            who.add(o);
        });
        JsonArray away = new JsonArray();
        for (Gone g : gone) {
            JsonObject o = new JsonObject();
            o.addProperty("story", g.story);
            o.addProperty("npc", g.npc.toString());
            o.addProperty("in", g.in.location().toString());
            o.add("at", Vec3.CODEC.encodeStart(JsonOps.INSTANCE, g.at).getOrThrow());
            o.addProperty("yaw", g.yaw);
            away.add(o);
        }
        JsonObject out = new JsonObject();
        out.add("gone", away);
        out.add("blocks", all);
        out.add("npcs", who);
        left.save(out);
        return out;
    }

    void load(JsonObject from) {
        left.load(from);
        if (from.has("gone"))
            for (JsonElement e : from.getAsJsonArray("gone")) {
                JsonObject o = e.getAsJsonObject();
                ResourceKey<Level> in = ResourceKey.create(
                        Registries.DIMENSION,
                        ResourceLocation.parse(o.get("in").getAsString()));
                Vec3 at = Vec3.CODEC.parse(JsonOps.INSTANCE, o.get("at")).getOrThrow();
                ResourceLocation npc = ResourceLocation.parse(o.get("npc").getAsString());
                gone.add(new Gone(
                        o.get("story").getAsString(), npc, in, at, o.get("yaw").getAsFloat()));
            }
        for (JsonElement e : from.getAsJsonArray("blocks")) {
            JsonObject o = e.getAsJsonObject();
            var at = GlobalPos.CODEC.parse(JsonOps.INSTANCE, o.get("at")).result();
            var before =
                    BlockState.CODEC.parse(JsonOps.INSTANCE, o.get("before")).result();
            var after = BlockState.CODEC.parse(JsonOps.INSTANCE, o.get("after")).result();
            if (at.isEmpty() || before.isEmpty() || after.isEmpty()) continue; // of a mod that is gone
            String inside = o.has("inside") ? o.get("inside").getAsString() : "";
            blocks.put(at.get(), new Was(o.get("story").getAsString(), before.get(), inside, after.get()));
        }
        for (JsonElement e : from.getAsJsonArray("npcs")) {
            JsonObject o = e.getAsJsonObject();
            Vec3.CODEC
                    .parse(JsonOps.INSTANCE, o.get("at"))
                    .result()
                    .ifPresent(at -> npcs.put(
                            UUID.fromString(o.get("id").getAsString()),
                            new Stood(
                                    o.get("story").getAsString(),
                                    at,
                                    o.get("back").getAsBoolean())));
        }
    }
}
