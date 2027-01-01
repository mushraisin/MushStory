package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a player was in the middle of when they left: a scene, talks, and talks that waited for their turn (D258). It goes
 * on from there when they are back, also after the world was closed. Without it a talk broken off by leaving was lost, and
 * what began it once did not begin it again.
 */
public final class StoryOpen {
    /** The client has to see the world first. */
    private static final int READY = 60;

    private static final Map<UUID, JsonObject> LEFT = new HashMap<>();
    /** Those who left while the world went on: their talks wait in it by themselves. */
    private static final Set<UUID> SAME = new HashSet<>();
    private static boolean over;

    private StoryOpen() {}

    private static JsonObject of(UUID who) {
        MceServices mce = MceServices.get();
        JsonObject o = new JsonObject();
        boolean watches = mce.scenes().watching(who).isPresent();
        JsonObject talks = mce.dialogues().turns.open(who, watches);
        // a talk that waits for its scene begins it again
        if (!talks.has("waits")) mce.scenes().open(who).ifPresent(s -> o.add("scene", s));
        if (!talks.getAsJsonArray("talks").isEmpty()) o.add("talks", talks.get("talks"));
        if (!talks.getAsJsonArray("next").isEmpty()) o.add("next", talks.get("next"));
        return o;
    }

    private static void keep(UUID who) {
        JsonObject o = of(who);
        if (!o.isEmpty()) LEFT.put(who, o);
    }

    public static void left(ServerPlayer p) {
        if (LEFT.containsKey(p.getUUID())) return; // they have left again before anything went on
        keep(p.getUUID());
        SAME.add(p.getUUID());
    }

    /** Scenes are about to be stopped. */
    public static void stopping(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!LEFT.containsKey(p.getUUID())) keep(p.getUUID());
        over = true;
    }

    public static JsonObject save() {
        JsonObject out = new JsonObject();
        LEFT.forEach((who, o) -> out.add(who.toString(), o));
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (over || server == null) return out;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (LEFT.containsKey(p.getUUID())) continue;
            JsonObject o = of(p.getUUID());
            if (!o.isEmpty()) out.add(p.getUUID().toString(), o);
        }
        return out;
    }

    public static void load(JsonObject from) {
        for (String who : from.keySet()) LEFT.put(UUID.fromString(who), from.getAsJsonObject(who));
    }

    public static void tick(MinecraftServer server) {
        if (LEFT.isEmpty()) return;
        MceServices mce = MceServices.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID who = p.getUUID();
            JsonObject o = LEFT.get(who);
            // somebody else still watches it, and they have come back into the middle of it
            if (o != null && mce.scenes().watching(who).filter(s -> leftScene(who, s.sceneId())).isPresent()) o.remove("scene");
            if (o == null || p.tickCount < READY || p.isDeadOrDying() || StoryPause.on(who) || mce.scenes().watching(who).isPresent()) continue;
            if (o.has("scene")) { // talks after it
                JsonObject s = o.remove("scene").getAsJsonObject();
                mce.scenes().goOn(p, ResourceLocation.parse(s.get("id").getAsString()), s.get("at").getAsInt());
                continue;
            }
            LEFT.remove(who);
            boolean same = SAME.remove(who);
            if (o.has("talks"))
                for (JsonElement e : o.getAsJsonArray("talks")) {
                    JsonObject t = e.getAsJsonObject();
                    mce.dialogues().turns.goOn(p, ResourceLocation.parse(t.get("id").getAsString()), t.get("node").getAsString(), t.has("voice"));
                }
            if (o.has("next") && !same)
                for (JsonElement e : o.getAsJsonArray("next")) mce.dialogues().startOrQueue(p, ResourceLocation.parse(e.getAsString()));
        }
    }

    /** They left in the middle of this scene and have not seen the rest yet. */
    public static boolean leftScene(UUID who, ResourceLocation id) {
        JsonObject o = LEFT.get(who);
        return o != null && o.has("scene") && o.getAsJsonObject("scene").get("id").getAsString().equals(id.toString());
    }

    /** One story begins anew: nothing of it goes on. */
    public static void forget(UUID who, String story) {
        JsonObject o = LEFT.get(who);
        if (o == null) return;
        String of = story + ":";
        if (o.has("scene") && o.getAsJsonObject("scene").get("id").getAsString().startsWith(of)) o.remove("scene");
        if (o.has("talks")) o.add("talks", without(o.getAsJsonArray("talks"), e -> e.getAsJsonObject().get("id").getAsString().startsWith(of)));
        if (o.has("next")) o.add("next", without(o.getAsJsonArray("next"), e -> e.getAsString().startsWith(of)));
    }

    private static JsonArray without(JsonArray all, java.util.function.Predicate<JsonElement> which) {
        JsonArray out = new JsonArray();
        for (JsonElement e : all) if (!which.test(e)) out.add(e);
        return out;
    }

    public static void clear() {
        LEFT.clear();
        SAME.clear();
        over = false;
    }
}
