package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Often;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What has happened for a player and on which day (D176), so the same words said twice do not count twice. A key
 * begins with the place in the story, which tells to which story it belongs.
 */
public final class StoryOnce implements StoryPart {
    private static final long DAY = 24000;

    private final Map<UUID, Map<String, Long>> all = new HashMap<>();
    private boolean dirty;
    private long day;

    private static long today(MinecraftServer server) {
        return Math.floorDiv(server.overworld().getDayTime(), DAY);
    }

    /** Whether it may happen now. */
    public boolean open(ServerPlayer p, String key, Often often) {
        if (often == Often.ALWAYS) return true;
        Long day = all.getOrDefault(p.getUUID(), Map.of()).get(key);
        return day == null || often == Often.DAY && day != today(p.server);
    }

    /** The same, and if so it has happened now. */
    public boolean take(ServerPlayer p, String key, Often often) {
        if (!open(p, key, often)) return false;
        if (often != Often.ALWAYS) {
            all.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).put(key, today(p.server));
            dirty = true;
        }
        return true;
    }

    /** The name of an action in one place: what is done is a part of it, so two of them there do not mix. */
    public static String key(String where, Action what) {
        String made = Action.CODEC
                .encodeStart(JsonOps.INSTANCE, what)
                .result()
                .map(JsonElement::toString)
                .orElse("");
        return where + "|" + what.type() + "|" + Integer.toHexString(made.hashCode());
    }

    /** What is said in a talk or shown in a scene may be seen again; everything else happens anew. */
    public static Often usual(String where) {
        return where.startsWith("dialogue ") || where.startsWith("scene ") ? Often.ONCE : Often.ALWAYS;
    }

    /** A new day: what was done for that day may be done again, and players are told who wants something. */
    @Override
    public void tick(MinecraftServer server) {
        long now = today(server);
        if (now == day) return;
        day = now;
        server.getPlayerList().getPlayers().forEach(MceServices.get().npcs()::sendTable);
    }

    /** Everything that belongs to one place counts anew: the author tries it once more. */
    public void anew(ServerPlayer p, String where) {
        Map<String, Long> mine = all.get(p.getUUID());
        if (mine != null) dirty |= mine.keySet().removeIf(k -> k.startsWith(where + " ") || k.startsWith(where + "|"));
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        Map<String, Long> mine = all.get(p.getUUID());
        if (mine != null) dirty |= mine.keySet().removeIf(k -> StoryWorld.story(k).equals(story));
    }

    @Override
    public void clear() {
        all.clear();
        dirty = false;
    }

    @Override
    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public JsonArray save() {
        JsonArray out = new JsonArray();
        all.forEach((who, mine) -> {
            JsonObject o = new JsonObject(), had = new JsonObject();
            o.addProperty("player", who.toString());
            mine.forEach(had::addProperty);
            o.add("had", had);
            out.add(o);
        });
        return out;
    }

    @Override
    public void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Map<String, Long> mine = new HashMap<>();
            o.getAsJsonObject("had")
                    .entrySet()
                    .forEach(x -> mine.put(x.getKey(), x.getValue().getAsLong()));
            all.put(UUID.fromString(o.get("player").getAsString()), mine);
        }
    }
}
