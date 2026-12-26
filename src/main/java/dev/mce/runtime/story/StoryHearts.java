package dev.mce.runtime.story;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Whose heart is heard until the story calms it (D72). Part of {@link StoryProgress}. */
final class StoryHearts {
    /** Only those without an end; the others are over sooner than anyone comes back. */
    private final Map<UUID, Action.Heart> all = new HashMap<>();

    /** True when it must be saved. */
    boolean start(ServerPlayer p, Action.Heart h) {
        send(p, h);
        return h.ticks() > 0 ? all.remove(p.getUUID()) != null : !h.equals(all.put(p.getUUID(), h));
    }

    boolean stop(ServerPlayer p, int blend) {
        MceNetwork.send(p, new KitPayloads.Heart(0, 0, blend, false, false));
        return all.remove(p.getUUID()) != null;
    }

    boolean beats(UUID who) {
        return all.containsKey(who);
    }

    void onLogin(ServerPlayer p) {
        if (all.containsKey(p.getUUID())) send(p, all.get(p.getUUID()));
    }

    private static void send(ServerPlayer p, Action.Heart h) {
        MceNetwork.send(p, new KitPayloads.Heart(h.rate(), h.power(), h.ticks(), h.sound(), h.faint()));
    }

    void clear() {
        all.clear();
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        all.forEach((who, h) ->
                Action.CODEC.encodeStart(JsonOps.INSTANCE, h).result().ifPresent(j -> o.add(who.toString(), j)));
        return o;
    }

    void load(JsonObject o) {
        o.entrySet().forEach(e -> {
            try {
                UUID who = UUID.fromString(e.getKey());
                Action.CODEC.parse(JsonOps.INSTANCE, e.getValue()).result().ifPresent(a -> {
                    if (a instanceof Action.Heart h) all.put(who, h);
                });
            } catch (IllegalArgumentException ignored) {
                // a broken player key costs only that player's heart
            }
        });
    }
}
