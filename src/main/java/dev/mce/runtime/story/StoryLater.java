package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.Action;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Actions that wait for their time (D65). The time goes on only while the player is here. Part of {@link StoryProgress}. */
final class StoryLater {
    private static final Codec<List<Action>> ACTIONS = Action.CODEC.listOf();
    /** A story that puts things off over and over must not fill the memory. */
    private static final int MOST = 256;
    /** Every so many ticks it is looked whether something has come. */
    private static final int LOOK = 5;

    private static final class Item {
        private final UUID player;
        private final List<Action> what;
        private final String where;
        private final Optional<Expr> until;
        private int left;
        /** A scene has put it off: it does not wait for the end of it. */
        private boolean inScene;

        private Item(UUID player, List<Action> what, String where, int left, Optional<Expr> until) {
            this.until = until;
            this.player = player;
            this.what = what;
            this.where = where;
            this.left = left;
        }
    }

    private final List<Item> items = new ArrayList<>();

    void add(ServerPlayer p, Action.Later l, String where) {
        if (items.size() >= MOST) return;
        Item i = new Item(p.getUUID(), l.actions(), where, l.ticks(), l.until());
        i.inScene = MceServices.get().scenes().watching(i.player).isPresent();
        items.add(i);
    }

    /** When the scene is over. */
    void after(ServerPlayer p, List<Action> what, String where) {
        if (items.size() < MOST) items.add(new Item(p.getUUID(), what, where, 1, Optional.empty()));
    }

    private static boolean waits(ServerPlayer p, Item i) {
        boolean watches = MceServices.get().scenes().watching(i.player).isPresent();
        if (!watches) i.inScene = false;
        return p.isDeadOrDying() || StoryPause.on(i.player) || watches && !i.inScene;
    }

    /** What it waits for has come, and nothing else holds the player. */
    private static boolean due(ServerPlayer p, Item i) {
        if (i.until.isEmpty()) return true;
        MceServices mce = MceServices.get();
        return p.tickCount % LOOK == 0
                && mce.scenes().watching(i.player).isEmpty()
                && !mce.dialogues().inDialogue(i.player)
                && Evaluator.test(i.until.get(), mce.npcs().context(p));
    }

    /** True when something changed. */
    boolean tick(MinecraftServer server) {
        if (items.isEmpty()) return false;
        for (Item i : List.copyOf(items)) { // what is run may put off more
            ServerPlayer p = server.getPlayerList().getPlayer(i.player);
            if (p == null || waits(p, i) || (i.left = Math.max(0, i.left - 1)) > 0 || !due(p, i)) continue;
            items.remove(i);
            Actions.run(p, i.what, i.where);
        }
        return true;
    }

    boolean forget(UUID player, String story) {
        return items.removeIf(
                i -> i.player.equals(player) && StoryWorld.story(i.where).equals(story));
    }

    void clear() {
        items.clear();
    }

    JsonArray save() {
        JsonArray out = new JsonArray();
        for (Item i : items) {
            ACTIONS.encodeStart(JsonOps.INSTANCE, i.what).result().ifPresent(what -> {
                JsonObject o = new JsonObject();
                o.addProperty("player", i.player.toString());
                o.addProperty("left", i.left);
                o.addProperty("where", i.where);
                i.until.flatMap(u -> ExprCodec.CODEC.encodeStart(JsonOps.INSTANCE, u).result())
                        .ifPresent(u -> o.add("until", u));
                o.add("do", what);
                out.add(o);
            });
        }
        return out;
    }

    void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            ACTIONS.parse(JsonOps.INSTANCE, o.get("do"))
                    .result()
                    .ifPresent(what -> items.add(new Item(
                            UUID.fromString(o.get("player").getAsString()),
                            what,
                            o.get("where").getAsString(),
                            o.get("left").getAsInt(),
                            o.has("until")
                                    ? ExprCodec.CODEC
                                            .parse(JsonOps.INSTANCE, o.get("until"))
                                            .result()
                                    : Optional.empty())));
        }
    }
}
