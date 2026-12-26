package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;

/** Saves and reads what each player has a set of. */
final class PlayerSets {
    private PlayerSets() {}

    static JsonObject write(Map<UUID, Set<ResourceLocation>> from) {
        JsonObject o = new JsonObject();
        from.forEach((player, ids) -> {
            JsonArray a = new JsonArray();
            ids.forEach(id -> a.add(id.toString()));
            o.add(player.toString(), a);
        });
        return o;
    }

    static void read(JsonObject from, Map<UUID, Set<ResourceLocation>> to) {
        from.entrySet().forEach(e -> {
            Set<ResourceLocation> ids = new LinkedHashSet<>();
            e.getValue().getAsJsonArray().forEach(id -> {
                ResourceLocation rl = ResourceLocation.tryParse(id.getAsString());
                if (rl != null) ids.add(rl);
            });
            try {
                to.put(UUID.fromString(e.getKey()), ids);
            } catch (IllegalArgumentException ignored) {
                // a broken player key costs only that player's list
            }
        });
    }
}
