package dev.mce.runtime.save;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentSync;

/**
 * A moment an author can go back to (D189): how far the stories are, what some players carry and feel, and where the
 * characters stand. Other players lose nothing of theirs when it is taken back.
 */
public final class Kept {
    private record Body(ResourceKey<Level> in, CompoundTag tag) {}

    private final JsonObject stories;
    private final Map<UUID, Body> players = new HashMap<>(), npcs = new HashMap<>();

    private Kept(JsonObject stories) {
        this.stories = stories;
    }

    public static Kept of(MinecraftServer server, Collection<ServerPlayer> who) {
        Kept k = new Kept(StorySave.now(MceServices.get()));
        for (ServerPlayer p : who) k.players.put(p.getUUID(), new Body(p.level().dimension(), p.saveWithoutId(new CompoundTag())));
        for (ServerLevel level : server.getAllLevels())
            for (Entity e : level.getAllEntities()) {
                CompoundTag tag = new CompoundTag();
                if (e instanceof NpcEntity n && n.shouldBeSaved() && n.save(tag)) k.npcs.put(n.getUUID(), new Body(level.dimension(), tag));
            }
        return k;
    }

    public void back(MinecraftServer server) {
        Set<UUID> others = server.getPlayerList().getPlayers().stream()
                .map(Entity::getUUID)
                .filter(u -> !players.containsKey(u))
                .collect(Collectors.toCollection(HashSet::new));
        MceServices mce = MceServices.get();
        JsonObject to = others.isEmpty()
                ? stories.deepCopy()
                : mix(stories, StorySave.now(mce), others).getAsJsonObject();
        StorySave.back(mce, server, to);
        npcs.forEach((id, b) -> stand(server, id, b));
        players.forEach((id, b) -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && !p.isDeadOrDying()) live(p, b);
        });
        server.getPlayerList().getPlayers().forEach(p -> StorySave.tell(mce, p));
    }

    // --- characters ---

    private static void stand(MinecraftServer server, UUID id, Body b) {
        ServerLevel to = server.getLevel(b.in);
        if (to == null) return;
        for (ServerLevel level : server.getAllLevels())
            if (level.getEntity(id) instanceof NpcEntity npc) {
                stand(npc, to, b);
                return;
            }
        // gone far away meanwhile: it is fetched from there
        if (NpcPlaces.fetch(server, id, npc -> stand(npc, to, b))) return;
        Entity made = EntityType.loadEntityRecursive(b.tag.copy(), to, e -> e);
        if (made != null) to.addFreshEntity(made);
    }

    private static void stand(NpcEntity npc, ServerLevel to, Body b) {
        npc.motion().cancelLead();
        npc.stopAnimation();
        if (npc.level() != to) {
            var at = b.tag.getList("Pos", net.minecraft.nbt.Tag.TAG_DOUBLE);
            npc.teleportTo(to, at.getDouble(0), at.getDouble(1), at.getDouble(2), Set.of(), npc.getYRot(), npc.getXRot());
            return;
        }
        npc.load(b.tag.copy());
        npc.setYHeadRot(npc.getYRot());
        npc.setYBodyRot(npc.getYRot());
    }

    // --- players ---

    private static void live(ServerPlayer p, Body b) {
        ServerLevel to = p.server.getLevel(b.in);
        if (to == null) return;
        p.closeContainer();
        p.stopRiding();
        p.removeAllEffects();
        CompoundTag tag = b.tag.copy();
        // how the author plays is not a part of the story
        tag.putInt("playerGameType", p.gameMode.getGameModeForPlayer().getId());
        CompoundTag can = new CompoundTag();
        p.getAbilities().addSaveData(can);
        tag.put("abilities", can.getCompound("abilities"));
        ServerLevel from = p.serverLevel();
        var was = p.position();
        p.load(tag);
        var at = p.position();
        float yaw = p.getYRot(), pitch = p.getXRot();
        if (to != from) p.setPos(was);
        p.teleportTo(to, at.x, at.y, at.z, yaw, pitch);
        p.setDeltaMovement(0, 0, 0);
        p.server.getPlayerList().sendAllPlayerInfo(p);
        p.server.getPlayerList().sendActivePlayerEffects(p);
        p.connection.send(new ClientboundSetExperiencePacket(p.experienceProgress, p.totalExperience, p.experienceLevel));
        p.onUpdateAbilities();
        AttachmentSync.syncInitialPlayerAttachments(p);
    }

    // --- several players ---

    /** What was, but what belongs to one of {@code others} is what it is now. */
    static JsonElement mix(JsonElement was, JsonElement now, Set<UUID> others) {
        Set<String> names = others.stream().map(UUID::toString).collect(Collectors.toSet());
        return mix(names, was, now);
    }

    private static JsonElement mix(Set<String> others, JsonElement was, JsonElement now) {
        if (was instanceof JsonObject a && now instanceof JsonObject b) {
            JsonObject out = new JsonObject();
            List<String> keys = new ArrayList<>(a.keySet());
            for (String k : b.keySet()) if (!a.has(k)) keys.add(k);
            for (String k : keys) {
                if (others.contains(k)) {
                    if (b.has(k)) out.add(k, b.get(k).deepCopy());
                } else if (a.has(k)) out.add(k, b.has(k) ? mix(others, a.get(k), b.get(k)) : a.get(k).deepCopy());
                else if (theirs(others, b.get(k))) out.add(k, mix(others, empty(b.get(k)), b.get(k)));
            }
            return out;
        }
        if (was instanceof JsonArray a && now instanceof JsonArray b) {
            JsonArray out = new JsonArray();
            for (JsonElement e : a) if (!theirs(others, e)) out.add(e.deepCopy());
            for (JsonElement e : b) if (theirs(others, e)) out.add(e.deepCopy());
            return out;
        }
        return was.deepCopy();
    }

    private static JsonElement empty(JsonElement like) {
        return like.isJsonArray() ? new JsonArray() : like.isJsonObject() ? new JsonObject() : like;
    }

    private static boolean theirs(Set<String> others, JsonElement e) {
        String all = e.toString();
        return others.stream().anyMatch(all::contains);
    }
}
