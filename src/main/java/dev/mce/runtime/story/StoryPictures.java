package dev.mce.runtime.story;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.timeline.PictureLayer;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** The look each player sees the game in until the story changes it (D60). Part of {@link StoryProgress}. */
final class StoryPictures {
    private final Map<UUID, Action.Filter> all = new HashMap<>();

    /** True when it must be saved. */
    boolean show(ServerPlayer p, Action.Filter f) {
        send(p, f, f.blend());
        boolean stays = f.look().isPresent() && f.ticks().isEmpty();
        return stays ? !f.equals(all.put(p.getUUID(), f)) : all.remove(p.getUUID()) != null;
    }

    boolean forget(ServerPlayer p) {
        return show(p, new Action.Filter(Optional.empty(), 1, Optional.empty(), 0, Optional.empty()));
    }

    void onLogin(ServerPlayer p) {
        if (all.containsKey(p.getUUID())) send(p, all.get(p.getUUID()), 0);
    }

    private static void send(ServerPlayer p, Action.Filter f, int blend) {
        MceNetwork.send(
                p,
                new KitPayloads.Picture(
                        f.look().map(l -> l.id),
                        f.power(),
                        f.color().orElse(PictureLayer.WHITE),
                        blend,
                        f.ticks().orElse(0)));
    }

    void clear() {
        all.clear();
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        all.forEach((who, f) ->
                Action.CODEC.encodeStart(JsonOps.INSTANCE, f).result().ifPresent(j -> o.add(who.toString(), j)));
        return o;
    }

    void load(JsonObject o) {
        o.entrySet().forEach(e -> {
            try {
                UUID who = UUID.fromString(e.getKey());
                Action.CODEC
                        .parse(JsonOps.INSTANCE, e.getValue())
                        .result()
                        .filter(Action.Filter.class::isInstance)
                        .ifPresent(a -> all.put(who, (Action.Filter) a));
            } catch (IllegalArgumentException ignored) {
                // a broken player key costs only that player's look
            }
        });
    }
}
