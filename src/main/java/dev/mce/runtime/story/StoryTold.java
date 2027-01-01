package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Often;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What a player has talked about: with whom and when, which talks are over, what they answered (D178). */
public final class StoryTold implements StoryPart {
    private static final long DAY = 24000;
    private static final String TEXTS = "mce.story.";
    /** So many days when they have never talked. */
    static final int NEVER = 9999;

    /** How often, and the time of the world when it was last. */
    private record Times(int many, long last) {}

    /** Keys are {@code talked ns:npc}, {@code heard ns:dialogue}, {@code chose ns:answer}. */
    private final Map<UUID, Map<String, Times>> all = new HashMap<>();

    private boolean dirty;

    public static StoryTold of() {
        return MceServices.get().progress().told();
    }

    /** A talk is over, in whatever way. */
    public void over(ServerPlayer p, ResourceLocation talk, Set<ResourceLocation> with) {
        add(p, "heard " + talk);
        with.forEach(npc -> add(p, "talked " + npc));
    }

    /** @param answer see {@link #answer} */
    public void chose(ServerPlayer p, String answer) {
        add(p, "chose " + answer);
    }

    /** An answer is known by its text key, written like an id: {@code story:rest.of.the.key}. */
    public static String answer(String key) {
        String own = key.startsWith(TEXTS) ? key.substring(TEXTS.length()) : "";
        int dot = own.indexOf('.');
        return dot < 0 ? key : own.substring(0, dot) + ":" + own.substring(dot + 1);
    }

    /** Whether a talk may be heard once more. */
    public boolean open(ServerPlayer p, ResourceLocation talk, Often often) {
        Times t = often == Often.ALWAYS ? null : find(p.getUUID(), "heard", talk.toString());
        return t == null || often == Often.DAY && t.last / DAY != p.server.overworld().getDayTime() / DAY;
    }

    private void add(ServerPlayer p, String key) {
        long now = p.server.overworld().getDayTime();
        all.computeIfAbsent(p.getUUID(), k -> new HashMap<>())
                .merge(key, new Times(1, now), (a, b) -> new Times(a.many + 1, now));
        dirty = true;
    }

    private Times find(UUID who, String of, String what) {
        return all.getOrDefault(who, Map.of()).get(of + " " + what);
    }

    public boolean is(UUID who, String of, String what) {
        return find(who, of, what) != null;
    }

    /** How many times they have talked. */
    int talked(UUID who, String npc) {
        Times t = find(who, "talked", npc);
        return t == null ? 0 : t.many;
    }

    /** How many days ago it was last. */
    int away(ServerPlayer p, String npc) {
        Times t = find(p.getUUID(), "talked", npc);
        return t == null
                ? NEVER
                : (int) Math.max(0, (p.server.overworld().getDayTime() - t.last) / DAY);
    }

    @Override
    public void tick(MinecraftServer server) {}

    @Override
    public void forget(ServerPlayer p, String story) {
        Map<String, Times> mine = all.get(p.getUUID());
        if (mine != null) dirty |= mine.keySet().removeIf(k -> k.startsWith(story + ":", k.indexOf(' ') + 1));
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
            mine.forEach((k, t) -> {
                JsonArray a = new JsonArray();
                a.add(t.many);
                a.add(t.last);
                had.add(k, a);
            });
            o.add("had", had);
            out.add(o);
        });
        return out;
    }

    @Override
    public void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Map<String, Times> mine = new HashMap<>();
            o.getAsJsonObject("had").entrySet().forEach(x -> {
                JsonArray a = x.getValue().getAsJsonArray();
                mine.put(x.getKey(), new Times(a.get(0).getAsInt(), a.get(1).getAsLong()));
            });
            all.put(UUID.fromString(o.get("player").getAsString()), mine);
        }
    }
}
