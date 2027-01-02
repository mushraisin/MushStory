package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Things characters have put somewhere and lamps they have put out (D118): gone and lit again when the story begins anew. */
final class StoryLeft {
    private record Thing(String story, boolean gone) {}

    /** What an author has put there and a character has taken or emptied. */
    private record Lost(String story, ResourceKey<Level> in, CompoundTag tag) {}

    private final Map<UUID, Thing> things = new HashMap<>();
    private final Map<GlobalPos, String> lamps = new HashMap<>();
    private final Map<UUID, Lost> lost = new HashMap<>();

    Set<String> stories() {
        Set<String> out = new java.util.HashSet<>(lamps.values());
        things.values().forEach(t -> out.add(t.story));
        lost.values().forEach(l -> out.add(l.story));
        return out;
    }

    int count() {
        return (int) things.values().stream().filter(t -> !t.gone).count() + lost.size() + lamps.size();
    }

    /** Before somebody takes it, or what is in it. */
    void takes(Entity thing, String story) {
        CompoundTag tag = new CompoundTag();
        if (!ours(thing) && thing.save(tag)) lost.putIfAbsent(thing.getUUID(), new Lost(story, thing.level().dimension(), tag));
    }

    private static void comes(MinecraftServer server, UUID id, Lost l) {
        ServerLevel level = server.getLevel(l.in);
        if (level == null) return;
        var at = l.tag.getList("Pos", Tag.TAG_DOUBLE);
        Vec3 v = new Vec3(at.getDouble(0), at.getDouble(1), at.getDouble(2));
        MceServices.get().npcs().reach().then(List.of(new dev.mce.runtime.npc.Reach.Spot(level, v)), () -> {
            if (level.getEntity(id) != null) level.getEntity(id).discard();
            Entity e = EntityType.loadEntityRecursive(l.tag.copy(), level, x -> x);
            if (e != null) level.addFreshEntity(e);
        });
    }

    void lies(Entity thing, String story) {
        things.put(thing.getUUID(), new Thing(story, false));
    }

    Set<UUID> things() {
        return things.keySet();
    }

    boolean ours(Entity thing) {
        return things.containsKey(thing.getUUID());
    }

    /** @return whether somebody had put it there */
    boolean forget(UUID thing) {
        return things.remove(thing) != null;
    }

    void lamp(ServerLevel level, BlockPos pos, String story, boolean off) {
        GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
        if (off) lamps.put(at, story);
        else lamps.remove(at);
        put(level, pos, off);
        for (ServerPlayer p : level.players()) tell(p, List.of(pos), off);
    }

    private static void put(ServerLevel level, BlockPos pos, boolean off) {
        if (MceServices.lamps().dark(level, pos) != off) MceServices.lamps().put(level, pos, off);
    }

    private static void tell(ServerPlayer p, List<BlockPos> some, boolean off) {
        JsonObject o = new JsonObject();
        JsonArray list = new JsonArray();
        for (BlockPos at : some) {
            list.add(at.getX());
            list.add(at.getY());
            list.add(at.getZ());
        }
        o.add("lamps", list);
        o.addProperty("off", off);
        o.addProperty("last", false);
        MceNetwork.send(p, new PlayPayloads.Told("lights", true, o.toString()));
    }

    /** The player has come into this world. */
    void tell(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<BlockPos> here = lamps.keySet().stream()
                .filter(at -> at.dimension().equals(level.dimension()))
                .map(GlobalPos::pos)
                .toList();
        if (here.isEmpty()) return;
        here.forEach(at -> put(level, at, true));
        tell(p, here, true);
    }

    void restore(MinecraftServer server, String story) {
        for (var e : List.copyOf(lamps.entrySet())) {
            if (!e.getValue().equals(story)) continue;
            ServerLevel level = server.getLevel(e.getKey().dimension());
            if (level != null) lamp(level, e.getKey().pos(), story, false);
            else lamps.remove(e.getKey());
        }
        for (var e : List.copyOf(lost.entrySet())) {
            if (!e.getValue().story.equals(story)) continue;
            lost.remove(e.getKey());
            comes(server, e.getKey(), e.getValue());
        }
        things.replaceAll((id, t) -> t.story.equals(story) ? new Thing(story, true) : t);
        for (ServerLevel level : server.getAllLevels())
            for (UUID id : List.copyOf(things.keySet())) {
                Entity e = level.getEntity(id);
                if (e != null) joins(e);
            }
    }

    /** @return whether it had to go */
    boolean joins(Entity e) {
        Thing t = things.get(e.getUUID());
        if (t == null || !t.gone) return false;
        things.remove(e.getUUID());
        e.discard();
        return true;
    }

    StoryLeft copy() {
        StoryLeft out = new StoryLeft();
        out.things.putAll(things);
        out.lamps.putAll(lamps);
        out.lost.putAll(lost);
        return out;
    }

    /** What was put there after this moment goes, lamps burn as they did. */
    void back(MinecraftServer server, StoryLeft was) {
        was.things.forEach((id, t) -> {
            if (things.containsKey(id)) return;
            things.put(id, new Thing(t.story, true));
            for (ServerLevel level : server.getAllLevels()) if (level.getEntity(id) != null) joins(level.getEntity(id));
        });
        was.lost.forEach((id, l) -> {
            if (!lost.containsKey(id)) comes(server, id, l);
        });
        Map<GlobalPos, String> then = Map.copyOf(lamps);
        was.lamps.forEach((at, story) -> {
            ServerLevel level = then.containsKey(at) ? null : server.getLevel(at.dimension());
            if (level != null) lamp(level, at.pos(), story, false);
        });
        then.forEach((at, story) -> {
            ServerLevel level = was.lamps.containsKey(at) ? null : server.getLevel(at.dimension());
            if (level != null) lamp(level, at.pos(), story, true);
        });
    }

    void taken(Entity e) {
        things.remove(e.getUUID());
        e.discard();
    }

    void clear() {
        things.clear();
        lamps.clear();
        lost.clear();
    }

    void save(JsonObject out) {
        JsonArray lie = new JsonArray(), dark = new JsonArray();
        things.forEach((id, t) -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", id.toString());
            o.addProperty("story", t.story);
            o.addProperty("gone", t.gone);
            lie.add(o);
        });
        lamps.forEach((at, story) -> {
            JsonObject o = new JsonObject();
            o.add("at", GlobalPos.CODEC.encodeStart(JsonOps.INSTANCE, at).getOrThrow());
            o.addProperty("story", story);
            dark.add(o);
        });
        JsonArray away = new JsonArray();
        lost.forEach((id, l) -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", id.toString());
            o.addProperty("story", l.story);
            o.addProperty("in", l.in.location().toString());
            o.addProperty("is", l.tag.toString());
            away.add(o);
        });
        out.add("lost", away);
        out.add("things", lie);
        out.add("lamps", dark);
    }

    void load(JsonObject from) {
        if (from.has("things"))
            for (JsonElement e : from.getAsJsonArray("things")) {
                JsonObject o = e.getAsJsonObject();
                things.put(
                        UUID.fromString(o.get("id").getAsString()),
                        new Thing(o.get("story").getAsString(), o.get("gone").getAsBoolean()));
            }
        if (from.has("lost"))
            for (JsonElement e : from.getAsJsonArray("lost")) {
                JsonObject o = e.getAsJsonObject();
                ResourceLocation in = ResourceLocation.tryParse(o.get("in").getAsString());
                try {
                    CompoundTag tag = TagParser.parseTag(o.get("is").getAsString());
                    if (in != null)
                        lost.put(
                                UUID.fromString(o.get("id").getAsString()),
                                new Lost(o.get("story").getAsString(), ResourceKey.create(Registries.DIMENSION, in), tag));
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException broken) {
                    // this one thing stays away
                }
            }
        if (from.has("lamps"))
            for (JsonElement e : from.getAsJsonArray("lamps")) {
                JsonObject o = e.getAsJsonObject();
                GlobalPos.CODEC
                        .parse(JsonOps.INSTANCE, o.get("at"))
                        .result()
                        .ifPresent(at -> lamps.put(at, o.get("story").getAsString()));
            }
    }
}
