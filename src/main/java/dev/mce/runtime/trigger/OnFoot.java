package dev.mce.runtime.trigger;

import dev.mce.data.model.Deed;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

/** How far the players go, and when they come to another biome: the game tells nobody of it. */
final class OnFoot {
    private static final int EVERY = 20;
    /** Faster than that they were carried or put somewhere, in blocks a second. */
    private static final double FAST = 12;

    private record Was(Vec3 at, Holder<Biome> biome, ServerPlayer who) {}

    private final Map<UUID, Was> was = new HashMap<>();

    void tick(MinecraftServer server, TriggerService triggers) {
        if (server.getTickCount() % EVERY != 7) return;
        was.keySet().removeIf(u -> server.getPlayerList().getPlayer(u) == null);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Was old = was.put(p.getUUID(), new Was(p.position(), p.level().getBiome(p.blockPosition()), p));
            if (old == null || old.who != p) continue;
            double far = p.position().subtract(old.at).horizontalDistance();
            if (far > 0.2 && far < FAST && !p.isPassenger()) triggers.did(p, Deed.Does.WALK, null, far, false);
            var now = was.get(p.getUUID()).biome;
            if (!now.equals(old.biome)) triggers.did(p, Deed.Does.PLACE, now, 1, false);
        }
    }
}
