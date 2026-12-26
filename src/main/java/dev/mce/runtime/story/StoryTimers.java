package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Time that runs out before the eyes of a player (D67). It stands still while they are away, dead or in a scene.
 * Part of {@link StoryProgress}.
 */
final class StoryTimers {
    private static final int MOST = 8, TELL = 20;

    private static final class Item {
        private final UUID player;
        private final Action.Timer what;
        private final String where;
        private int left;

        private Item(UUID player, Action.Timer what, String where, int left) {
            this.player = player;
            this.what = what;
            this.where = where;
            this.left = left;
        }

        private boolean is(UUID who, String name, String story) {
            return player.equals(who)
                    && what.name().equals(name)
                    && StoryWorld.story(where).equals(story);
        }
    }

    private final List<Item> items = new ArrayList<>();

    void start(ServerPlayer p, Action.Timer t, String where) {
        items.removeIf(i -> i.is(p.getUUID(), t.name(), StoryWorld.story(where)));
        if (items.stream().filter(i -> i.player.equals(p.getUUID())).count() < MOST)
            items.add(new Item(p.getUUID(), t, where, t.ticks()));
        send(p);
    }

    boolean stop(ServerPlayer p, String name, String where) {
        boolean any = items.removeIf(i -> i.is(p.getUUID(), name, StoryWorld.story(where)));
        if (any) send(p);
        return any;
    }

    /** True when something changed. */
    boolean tick(MinecraftServer server) {
        if (items.isEmpty()) return false;
        boolean any = false;
        for (Item i : List.copyOf(items)) { // what is run may start or stop others
            ServerPlayer p = server.getPlayerList().getPlayer(i.player);
            if (p == null || !items.contains(i) || !runs(p)) continue;
            any = true;
            if (--i.left > 0) continue;
            items.remove(i);
            send(p);
            Actions.run(p, i.what.actions(), i.where);
        }
        if (server.getTickCount() % TELL == 0)
            items.stream().map(i -> i.player).distinct().toList().forEach(who -> {
                ServerPlayer p = server.getPlayerList().getPlayer(who);
                if (p != null) send(p);
            });
        return any;
    }

    private static boolean runs(ServerPlayer p) {
        return !p.isDeadOrDying()
                && MceServices.get().scenes().watching(p.getUUID()).isEmpty();
    }

    void send(ServerPlayer p) {
        List<KitPayloads.Clock> all = items.stream()
                .filter(i -> i.player.equals(p.getUUID()))
                .map(i -> new KitPayloads.Clock(i.what.text(), i.left, i.what.ticks()))
                .toList();
        MceNetwork.send(p, new KitPayloads.Clocks(all, runs(p)));
    }

    boolean forget(ServerPlayer p, String story) {
        boolean any = items.removeIf(
                i -> i.player.equals(p.getUUID()) && StoryWorld.story(i.where).equals(story));
        if (any) send(p);
        return any;
    }

    void clear() {
        items.clear();
    }

    JsonArray save() {
        JsonArray out = new JsonArray();
        for (Item i : items) {
            Action.CODEC.encodeStart(JsonOps.INSTANCE, i.what).result().ifPresent(what -> {
                JsonObject o = new JsonObject();
                o.addProperty("player", i.player.toString());
                o.addProperty("left", i.left);
                o.addProperty("where", i.where);
                o.add("timer", what);
                out.add(o);
            });
        }
        return out;
    }

    void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Action.CODEC.parse(JsonOps.INSTANCE, o.get("timer")).result().ifPresent(what -> {
                if (what instanceof Action.Timer t)
                    items.add(new Item(
                            UUID.fromString(o.get("player").getAsString()),
                            t,
                            o.get("where").getAsString(),
                            o.get("left").getAsInt()));
            });
        }
    }
}
