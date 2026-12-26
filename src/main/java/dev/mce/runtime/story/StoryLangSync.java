package dev.mce.runtime.story;

import dev.mce.data.StoryRegistry;
import dev.mce.runtime.net.LangPayload;
import dev.mce.runtime.net.MceNetwork;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Sends the story text table to clients (D2): on login and after every registry rebuild. The
 * table is en_us overlaid with the player's language, so the client falls back to English per key.
 */
public final class StoryLangSync {
    static final String FALLBACK = "en_us";
    /** Payload budget per chunk, in UTF-8 bytes of keys and values (vanilla limit is 1 MB). */
    static final int CHUNK_BYTES = 48 * 1024;

    private final Supplier<StoryRegistry> registry;

    public StoryLangSync(Supplier<StoryRegistry> registry) {
        this.registry = registry;
    }

    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) send(p, registry.get());
    }

    /** Called by {@link StoryManager} after a rebuild. */
    public void onRebuild(MinecraftServer server, StoryRegistry r) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) send(p, r);
    }

    public void send(ServerPlayer player, StoryRegistry r) {
        String locale = player.clientInformation().language().toLowerCase(java.util.Locale.ROOT);
        for (LangPayload part : payloads(r, locale)) MceNetwork.send(player, part);
    }

    static List<LangPayload> payloads(StoryRegistry r, String locale) {
        Map<String, String> table = new HashMap<>(r.lang().getOrDefault(FALLBACK, Map.of()));
        if (!locale.equals(FALLBACK)) table.putAll(r.lang().getOrDefault(locale, Map.of()));
        List<Map<String, String>> chunks = new ArrayList<>();
        Map<String, String> chunk = new HashMap<>();
        int bytes = 0;
        for (Map.Entry<String, String> e : table.entrySet()) {
            int size = e.getKey().length() * 3 + e.getValue().length() * 3; // UTF-8 upper bound
            if (bytes + size > CHUNK_BYTES && !chunk.isEmpty()) {
                chunks.add(chunk);
                chunk = new HashMap<>();
                bytes = 0;
            }
            chunk.put(e.getKey(), e.getValue());
            bytes += size;
        }
        chunks.add(chunk);
        List<LangPayload> out = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            out.add(new LangPayload(r.revision(), locale, i, chunks.size(), chunks.get(i)));
        }
        return out;
    }
}
