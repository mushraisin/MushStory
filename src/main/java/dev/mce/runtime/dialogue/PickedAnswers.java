package dev.mce.runtime.dialogue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Answers marked {@code once} that each player has used; kept with the world (D22). */
public final class PickedAnswers {
    private final Map<UUID, Set<String>> picked = new HashMap<>();
    private boolean dirty;

    boolean has(UUID player, String key) {
        return picked.getOrDefault(player, Set.of()).contains(key);
    }

    void add(UUID player, String key) {
        dirty |= picked.computeIfAbsent(player, k -> new HashSet<>()).add(key);
    }

    /** All answers of one story are on offer again. Keys start with the dialogue id. */
    public void forget(UUID player, String namespace) {
        Set<String> keys = picked.get(player);
        if (keys != null) dirty |= keys.removeIf(k -> k.startsWith(namespace + ":"));
    }

    void clear() {
        picked.clear();
    }

    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    public JsonObject save() {
        JsonObject o = new JsonObject();
        picked.forEach((player, keys) -> {
            JsonArray a = new JsonArray();
            keys.forEach(a::add);
            o.add(player.toString(), a);
        });
        return o;
    }

    public void load(JsonObject o) {
        picked.clear();
        o.entrySet().forEach(e -> {
            try {
                Set<String> keys = picked.computeIfAbsent(UUID.fromString(e.getKey()), k -> new HashSet<>());
                e.getValue().getAsJsonArray().forEach(k -> keys.add(k.getAsString()));
            } catch (IllegalArgumentException ignored) {
                // skip a broken player key
            }
        });
    }
}
