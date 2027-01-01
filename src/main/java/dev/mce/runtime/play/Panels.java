package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Enums;
import dev.mce.data.model.PanelDef;
import dev.mce.data.model.Paneled;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.StoryProgress;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The panels that are there by themselves, and the keys authors have given a meaning (D236). */
public final class Panels {
    /** The part of the client that listens to the keys. */
    public static final String KEYS = "keys";

    private static final int EVERY = 10;

    private static final Map<ServerPlayer, Set<String>> TOLD = new WeakHashMap<>();

    private Panels() {}

    public static void tick(MinecraftServer server, StoryProgress progress) {
        if (server.getTickCount() % EVERY != 3) return;
        StoryRegistry now = MceServices.get().stories().current();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Set<String> keys = new TreeSet<>();
            now.panels().forEach((id, d) -> {
                if (!plays(progress, p, id)) return;
                d.key().ifPresent(keys::add);
                if (d.always() && !d.window() && progress.own("panel").of(p.getUUID(), id.toString()) == null)
                    progress.own(p, new Paneled.Panel(id, true), Always.WORLD);
            });
            now.triggers().forEach((id, t) -> {
                if (t.when() == Enums.TriggerWhen.KEY && plays(progress, p, id)) t.of().ifPresent(keys::add);
            });
            if (keys.equals(TOLD.getOrDefault(p, Set.of()))) continue;
            TOLD.put(p, keys);
            JsonObject o = new JsonObject();
            JsonArray all = new JsonArray();
            keys.forEach(all::add);
            o.add("keys", all);
            MceNetwork.send(p, new PlayPayloads.Told(KEYS, true, o.toString()));
        }
    }

    /** What belongs to another story than the one the player is in is not for them. */
    private static boolean plays(StoryProgress progress, ServerPlayer p, ResourceLocation id) {
        return progress.plays(p.getUUID()).map(s -> s.id().getNamespace().equals(id.getNamespace())).orElse(true);
    }

    /** The player has pressed one of those keys. */
    public static void pressed(ServerPlayer p, JsonObject o) {
        String key = o.has("key") ? o.get("key").getAsString() : "";
        if (!TOLD.getOrDefault(p, Set.of()).contains(key) || p.isDeadOrDying() || p.isSpectator()) return;
        MceServices all = MceServices.get();
        all.triggers().key(p, key);
        StoryProgress progress = all.progress();
        all.stories().current().panels().forEach((id, d) -> {
            if (!d.key().orElse("").equals(key) || !plays(progress, p, id)) return;
            boolean there = progress.own("panel").of(p.getUUID(), id.toString()) instanceof PanelRun r && r.what.on();
            if (!there && d.require().isPresent() && !Evaluator.test(d.require().get(), all.npcs().context(p))) return;
            progress.own(p, new Paneled.Panel(id, !there), "panel " + id);
        });
    }
}
