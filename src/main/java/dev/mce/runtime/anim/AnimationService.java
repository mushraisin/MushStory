package dev.mce.runtime.anim;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.AnimDef;
import dev.mce.runtime.net.AnimPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Sends animation definitions to clients and starts animations on real players (D23). Characters
 * carry their animation in their own entity data; scenes animate the viewer from the timeline.
 */
public final class AnimationService {
    /** An animation id that means "back to normal"; a real file with one empty pose. */
    public static final ResourceLocation NONE = ResourceLocation.fromNamespaceAndPath("mce", "none");

    private final Supplier<StoryRegistry> registry;
    private final Map<UUID, AnimPayloads.Player> playing = new HashMap<>();
    private byte[] table = new byte[0];
    private int tableRevision = -1;

    public AnimationService(Supplier<StoryRegistry> registry) {
        this.registry = registry;
    }

    public boolean exists(ResourceLocation id) {
        return registry.get().animations().containsKey(id);
    }

    public void play(ServerPlayer p, ResourceLocation id, boolean loop, double speed) {
        AnimDef def = registry.get().animations().get(id);
        var payload = new AnimPayloads.Player(
                p.getId(),
                id.toString(),
                loop || def != null && def.loop(),
                speed,
                p.level().getGameTime());
        if (id.equals(NONE)) playing.remove(p.getUUID());
        else playing.put(p.getUUID(), payload);
        everyoneNear(p, payload);
    }

    public void stop(ServerPlayer p) {
        if (playing.containsKey(p.getUUID())) play(p, NONE, false, 1);
    }

    private static void everyoneNear(ServerPlayer p, AnimPayloads.Player payload) {
        MceNetwork.send(p, payload);
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other != p && other.distanceToSqr(p) < 160 * 160) MceNetwork.send(other, payload);
        }
    }

    private void sendTable(ServerPlayer p) {
        StoryRegistry r = registry.get();
        if (tableRevision != r.revision()) {
            JsonObject o = new JsonObject();
            r.animations()
                    .forEach((id, def) -> o.add(
                            id.toString(),
                            AnimDef.CODEC.encodeStart(JsonOps.INSTANCE, def).getOrThrow()));
            table = ScenePayloads.gzip(o.toString());
            tableRevision = r.revision();
        }
        MceNetwork.send(p, new AnimPayloads.Table(table));
    }

    public void onRebuild(MinecraftServer server, StoryRegistry ignored) {
        server.getPlayerList().getPlayers().forEach(this::sendTable);
    }

    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sendTable(p);
    }

    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        playing.remove(event.getEntity().getUUID());
    }

    /** Someone came into view while an animation is already running. */
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer)) return;
        AnimPayloads.Player p = playing.get(event.getTarget().getUUID());
        if (p != null) MceNetwork.send(viewer, p);
    }
}
