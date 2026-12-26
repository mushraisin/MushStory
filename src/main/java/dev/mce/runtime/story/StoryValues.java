package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Slots;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Hour;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.play.Fragments;
import dev.mce.runtime.variables.VariableStore;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Tells each player the names and numbers that stand in the texts of the stories, see {@link Slots} (D179). */
public final class StoryValues {
    private static final int EVERY = 10;

    private Set<String> asked = Set.of();
    private final Map<UUID, Map<String, String>> told = new HashMap<>();

    /** Texts first, then what stands in them. */
    public static void listen(IEventBus bus, StoryManager stories, VariableStore variables) {
        StoryValues v = new StoryValues();
        stories.addRebuildListener((server, r) -> v.onRebuild(r));
        variables.addListener((id, player, was, now) -> v.changed(id, player));
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            v.told.remove(p.getUUID());
            v.tell(p);
        });
        bus.addListener(ServerTickEvent.Post.class, e -> v.tick(e.getServer()));
    }

    /** At once: the next line may say it already. */
    private void changed(ResourceLocation id, UUID player) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !asked.contains(id.toString())) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (player == null || player.equals(p.getUUID())) tell(p);
    }

    /** The texts have changed: which values stand in them. */
    private void onRebuild(StoryRegistry r) {
        Set<String> all = new HashSet<>();
        r.lang().values().forEach(texts -> texts.forEach((k, t) -> Slots.find(k, t, (name, chooses) -> all.add(name))));
        asked = Set.copyOf(all);
        told.clear();
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY == 0) server.getPlayerList().getPlayers().forEach(this::tell);
    }

    private void tell(ServerPlayer p) {
        if (asked.isEmpty()) return;
        Map<String, String> had = told.computeIfAbsent(p.getUUID(), k -> new HashMap<>()), fresh = new HashMap<>();
        for (String name : asked) {
            String now = value(p, name);
            if (now != null && !now.equals(had.put(name, now))) fresh.put(name, now);
        }
        if (!fresh.isEmpty()) MceNetwork.send(p, new KitPayloads.Values(fresh));
    }

    private static String value(ServerPlayer p, String name) {
        long time = p.server.overworld().getDayTime();
        return switch (name) {
            case "player" -> p.getGameProfile().getName();
            case "day" -> String.valueOf(time / 24000 + 1);
            case "time" -> {
                int minutes = (int) (Hour.of(time) * 60);
                yield String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
            }
            case "fragments" -> String.valueOf(Fragments.in(p));
            default -> {
                ResourceLocation id = ResourceLocation.tryParse(name);
                yield id == null
                        ? null
                        : MceServices.get()
                                .variables()
                                .get(id, p.getUUID())
                                .map(StoryValues::words)
                                .orElse(null);
            }
        };
    }

    private static String words(Value v) {
        return switch (v) {
            case Value.Bool b -> String.valueOf(b.value());
            case Value.Int i -> String.valueOf(i.value());
            case Value.Flt f -> String.format(Locale.ROOT, "%.2f", f.value()).replaceAll("\\.?0+$", "");
            case Value.Str s -> s.value();
        };
    }
}
