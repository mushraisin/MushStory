package dev.mce.runtime.story;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Journey;
import dev.mce.data.model.NpcDef;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * How people look since the story changed it, for each player on their own (D268). Everybody sees what a player wears;
 * what a character wears is seen by those in whose story it was put on. Part of {@link StoryProgress}.
 */
public final class StoryClothes {
    /** @param story who put it on, so that it goes when this story begins anew */
    private record Worn(NpcDef.Model model, String story) {}

    private final Map<UUID, Map<String, Worn>> all = new HashMap<>();
    private boolean dirty;

    /** @param who a character, or {@link Hero#ME} for the player themselves */
    public Optional<NpcDef.Model> of(UUID player, String who) {
        return Optional.ofNullable(all.getOrDefault(player, Map.of()).get(who)).map(Worn::model);
    }

    /** What is seen on the player right now: their own clothes, or those of the character they play. */
    public Optional<NpcDef.Model> on(UUID player) {
        return of(player, who(player));
    }

    private static String who(UUID player) {
        return PlayerContext.played(player).map(ResourceLocation::toString).orElse(Hero.ME);
    }

    void change(ServerPlayer p, Journey.Dress d, String where) {
        String who = d.npc().map(ResourceLocation::toString).orElseGet(() -> who(p.getUUID()));
        Map<String, Worn> mine = all.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        if (d.model().isPresent()) mine.put(who, new Worn(d.model().get(), StoryWorld.story(where)));
        else mine.remove(who);
        dirty = true;
        told(p);
    }

    /** What a story has put on is taken off. */
    public void asBefore(ServerPlayer p, String story) {
        if (!forget(p, story)) return;
        dirty = true;
        told(p);
    }

    private static void told(ServerPlayer p) {
        p.server.getPlayerList().getPlayers().forEach(MceServices.get().npcs()::sendTable);
    }

    boolean forget(ServerPlayer p, String story) {
        Map<String, Worn> mine = all.get(p.getUUID());
        return mine != null && mine.entrySet()
                .removeIf(e -> e.getValue().story.equals(story) || e.getKey().startsWith(story + ":"));
    }

    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    void clear() {
        all.clear();
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        all.forEach((player, mine) -> {
            JsonObject of = new JsonObject();
            mine.forEach((who, w) -> NpcDef.MODEL_CODEC
                    .encodeStart(JsonOps.INSTANCE, w.model)
                    .result()
                    .ifPresent(m -> {
                        JsonObject one = new JsonObject();
                        one.add("model", m);
                        one.addProperty("story", w.story);
                        of.add(who, one);
                    }));
            if (!of.isEmpty()) o.add(player.toString(), of);
        });
        return o;
    }

    void load(JsonObject o) {
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            try {
                Map<String, Worn> mine = all.computeIfAbsent(UUID.fromString(e.getKey()), k -> new HashMap<>());
                e.getValue().getAsJsonObject().entrySet().forEach(x -> {
                    JsonObject one = x.getValue().getAsJsonObject();
                    NpcDef.MODEL_CODEC
                            .parse(JsonOps.INSTANCE, one.get("model"))
                            .result()
                            .ifPresent(m -> mine.put(x.getKey(), new Worn(m, one.get("story").getAsString())));
                });
            } catch (RuntimeException ignored) {
                // broken clothes cost only that player's clothes
            }
        }
    }
}
