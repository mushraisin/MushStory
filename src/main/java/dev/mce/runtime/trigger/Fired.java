package dev.mce.runtime.trigger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.Enums;
import dev.mce.data.model.TriggerDef;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;

/** Which triggers have fired, for whom and when, and what was counted for those that wait for a deed. */
final class Fired {
    private final Set<ResourceLocation> once = new HashSet<>();
    private final Map<ResourceLocation, Set<UUID>> perPlayer = new HashMap<>();
    private final Map<ResourceLocation, Map<UUID, Long>> last = new HashMap<>();
    private final Map<ResourceLocation, Map<UUID, Double>> counted = new HashMap<>();
    private boolean dirty;

    /** The rules of repeating allow it now. */
    boolean open(UUID who, ResourceLocation id, TriggerDef def, long now) {
        return switch (def.repeat()) {
            case ONCE -> !once.contains(id);
            case ONCE_PER_PLAYER -> !perPlayer.getOrDefault(id, Set.of()).contains(who);
            case COOLDOWN -> {
                Long t = last.getOrDefault(id, Map.of()).get(who);
                yield t == null || now - t >= def.cooldown().orElse(0);
            }
            case ALWAYS -> true;
        };
    }

    void add(UUID who, ResourceLocation id, TriggerDef def, long now) {
        if (def.repeat() == Enums.TriggerRepeat.ONCE) once.add(id);
        if (def.repeat() == Enums.TriggerRepeat.ONCE_PER_PLAYER)
            perPlayer.computeIfAbsent(id, k -> new HashSet<>()).add(who);
        last.computeIfAbsent(id, k -> new HashMap<>()).put(who, now);
        dirty = true;
    }

    /** It has happened for this player, or for everybody. */
    boolean was(UUID who, ResourceLocation id) {
        return once.contains(id)
                || perPlayer.getOrDefault(id, Set.of()).contains(who)
                || last.getOrDefault(id, Map.of()).containsKey(who);
    }

    /** When it was last for this player, else for the one it happened to; null when it never was. */
    Long when(UUID who, ResourceLocation id) {
        Map<UUID, Long> all = last.getOrDefault(id, Map.of());
        return all.containsKey(who) || !once.contains(id)
                ? all.get(who)
                : all.values().stream().max(Long::compare).orElse(null);
    }

    void count(UUID who, ResourceLocation id, double much) {
        counted.computeIfAbsent(id, k -> new HashMap<>()).merge(who, much, Double::sum);
        dirty = true;
    }

    double count(UUID who, ResourceLocation id) {
        return counted.getOrDefault(id, Map.of()).getOrDefault(who, 0.0);
    }

    void uncount(UUID who, ResourceLocation id) {
        if (counted.containsKey(id)) counted.get(id).remove(who);
    }

    void reset(ResourceLocation id) {
        once.remove(id);
        perPlayer.remove(id);
        last.remove(id);
        counted.remove(id);
        dirty = true;
    }

    void clear() {
        once.clear();
        perPlayer.clear();
        last.clear();
        counted.clear();
    }

    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    // --- save (Enums import keeps the repeat names in one place) ---

    JsonObject save() {
        JsonObject o = new JsonObject(), per = new JsonObject();
        JsonArray all = new JsonArray();
        once.forEach(id -> all.add(id.toString()));
        o.add(Enums.TriggerRepeat.ONCE.id, all);
        perPlayer.forEach((id, players) -> {
            JsonArray a = new JsonArray();
            players.forEach(u -> a.add(u.toString()));
            per.add(id.toString(), a);
        });
        o.add(Enums.TriggerRepeat.ONCE_PER_PLAYER.id, per);
        o.add("counted", numbers(counted));
        o.add("last", numbers(last));
        return o;
    }

    private static <N extends Number> JsonObject numbers(Map<ResourceLocation, Map<UUID, N>> of) {
        JsonObject out = new JsonObject();
        of.forEach((id, players) -> {
            JsonObject a = new JsonObject();
            players.forEach((u, much) -> a.addProperty(u.toString(), much));
            out.add(id.toString(), a);
        });
        return out;
    }

    void load(JsonObject o) {
        clear();
        each(o, "counted", (id, players) -> players.getAsJsonObject().entrySet().forEach(p -> who(p.getKey(), u -> counted
                .computeIfAbsent(id, k -> new HashMap<>())
                .put(u, p.getValue().getAsDouble()))));
        each(o, "last", (id, players) -> players.getAsJsonObject().entrySet().forEach(p -> who(p.getKey(), u -> last
                .computeIfAbsent(id, k -> new HashMap<>())
                .put(u, p.getValue().getAsLong()))));
        each(o, Enums.TriggerRepeat.ONCE_PER_PLAYER.id, (id, players) -> players.getAsJsonArray()
                .forEach(u -> who(u.getAsString(), x -> perPlayer
                        .computeIfAbsent(id, k -> new HashSet<>())
                        .add(x))));
        if (o.has(Enums.TriggerRepeat.ONCE.id))
            o.getAsJsonArray(Enums.TriggerRepeat.ONCE.id).forEach(e -> {
                ResourceLocation id = ResourceLocation.tryParse(e.getAsString());
                if (id != null) once.add(id);
            });
    }

    private static void each(JsonObject o, String part, BiConsumer<ResourceLocation, JsonElement> to) {
        if (!o.has(part)) return;
        o.getAsJsonObject(part).entrySet().forEach(e -> {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            if (id != null) to.accept(id, e.getValue());
        });
    }

    private static void who(String s, java.util.function.Consumer<UUID> to) {
        try {
            to.accept(UUID.fromString(s));
        } catch (IllegalArgumentException ignored) {
            // a broken entry only loses that one record
        }
    }
}
