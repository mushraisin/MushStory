package dev.mce.runtime.story;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.SoundPayloads;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** The music each player hears until the story changes it (D64). Part of {@link StoryProgress}. */
final class StoryMusic {
    private final Map<UUID, Action.Music> all = new HashMap<>();

    /** True when it must be saved. */
    boolean play(ServerPlayer p, Action.Music m) {
        send(p, m, m.fade());
        return m.sound().isPresent() ? !m.equals(all.put(p.getUUID(), m)) : all.remove(p.getUUID()) != null;
    }

    boolean forget(ServerPlayer p) {
        return play(p, Action.Music.NONE);
    }

    void onLogin(ServerPlayer p) {
        if (all.containsKey(p.getUUID())) send(p, all.get(p.getUUID()), 40);
    }

    private static void send(ServerPlayer p, Action.Music m, int fade) {
        MceNetwork.send(p, new SoundPayloads.Music(m.sound().map(ResourceLocation::toString), m.volume(), fade));
    }

    void clear() {
        all.clear();
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        all.forEach((who, m) ->
                Action.CODEC.encodeStart(JsonOps.INSTANCE, m).result().ifPresent(j -> o.add(who.toString(), j)));
        return o;
    }

    void load(JsonObject o) {
        o.entrySet().forEach(e -> {
            try {
                UUID who = UUID.fromString(e.getKey());
                Action.CODEC
                        .parse(JsonOps.INSTANCE, e.getValue())
                        .result()
                        .filter(Action.Music.class::isInstance)
                        .ifPresent(a -> all.put(who, (Action.Music) a));
            } catch (IllegalArgumentException ignored) {
                // a broken player key costs only that player's music
            }
        });
    }
}
