package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Play;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Who runs from what (D80). After a restart of the server the chase begins from its start. */
public final class StoryChases implements StoryPart {
    private final Map<UUID, ChaseRun> all = new HashMap<>();
    private boolean dirty;

    void start(ServerPlayer p, Play.Run what, String where) {
        stop(p.getUUID(), p);
        all.put(p.getUUID(), new ChaseRun(what.chase(), where));
        dirty = true;
    }

    private void stop(UUID who, ServerPlayer p) {
        ChaseRun was = all.remove(who);
        if (was == null) return;
        was.end(p);
        dirty = true;
    }

    public boolean runs(UUID who) {
        return all.containsKey(who);
    }

    @Override
    public void tick(MinecraftServer server) {
        for (UUID who : List.copyOf(all.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(who);
            ChaseRun c = all.get(who);
            if (p == null || c == null || c.tick(p)) continue;
            stop(who, p);
            Actions.run(p, c.what.then(), c.where);
        }
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        ChaseRun c = all.get(p.getUUID());
        if (c != null && StoryWorld.story(c.where).equals(story)) stop(p.getUUID(), p);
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
        all.forEach((who, c) -> Action.CODEC
                .encodeStart(JsonOps.INSTANCE, new Play.Run(c.what))
                .result()
                .ifPresent(what -> {
                    JsonObject o = new JsonObject();
                    o.addProperty("player", who.toString());
                    o.addProperty("where", c.where);
                    o.add("chase", what);
                    out.add(o);
                }));
        return out;
    }

    @Override
    public void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Action.CODEC.parse(JsonOps.INSTANCE, o.get("chase")).result().ifPresent(what -> {
                if (what instanceof Play.Run r)
                    all.put(
                            UUID.fromString(o.get("player").getAsString()),
                            new ChaseRun(r.chase(), o.get("where").getAsString()));
            });
        }
    }
}
