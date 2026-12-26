package dev.mce.runtime.scene;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Lets the dead see who is in a scene (D42). A second after a death the game takes the player out of the
 * level and stops sending them entities, so a scene would be an empty stage. While they watch, they are
 * sent entities again; before they come back to life that is undone, or the game would think that the
 * new body sees them already.
 */
public final class LastSight {
    private static final int PERIOD = 4;

    private final SceneDirector scenes;
    private final Map<UUID, ServerPlayer> shown = new HashMap<>();

    public LastSight(SceneDirector scenes) {
        this.scenes = scenes;
    }

    public void tick(MinecraftServer server) {
        if (server.getTickCount() % PERIOD != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isRemoved() && scenes.watching(p.getUUID()).isPresent()) show(p);
        }
        shown.values().removeIf(p -> {
            boolean still = server.getPlayerList().getPlayer(p.getUUID()) == p
                    && scenes.watching(p.getUUID()).isPresent();
            if (!still) hide(p);
            return !still;
        });
    }

    private void show(ServerPlayer p) {
        shown.put(p.getUUID(), p);
        int far = Math.min(p.requestedViewDistance(), p.server.getPlayerList().getViewDistance());
        p.setChunkTrackingView(ChunkTrackingView.of(p.chunkPosition(), far));
        p.serverLevel().getChunkSource().chunkMap.entityMap.values().forEach(e -> e.updatePlayer(p));
    }

    private void hide(ServerPlayer p) {
        p.setChunkTrackingView(ChunkTrackingView.EMPTY);
        p.serverLevel().getChunkSource().chunkMap.entityMap.values().forEach(e -> e.removePlayer(p));
    }

    /** The player gets a new body, with the old connection. */
    public void onClone(PlayerEvent.Clone e) {
        ServerPlayer old = shown.remove(e.getEntity().getUUID());
        if (old != null) hide(old);
    }

    public void clear() {
        shown.clear();
    }
}
