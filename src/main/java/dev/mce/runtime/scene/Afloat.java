package dev.mce.runtime.scene;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Players whom the story holds in the air: on a piece of land that flies, in a stream. A server without flying throws
 * out whoever hangs over nothing for four seconds; these it has to leave alone (D276).
 */
public final class Afloat {
    private static final int LASTS = 60;

    private static final Map<UUID, Integer> UNTIL = new ConcurrentHashMap<>();

    private Afloat() {}

    public static void hold(ServerPlayer p) {
        UNTIL.put(p.getUUID(), p.server.getTickCount() + LASTS);
    }

    public static boolean is(Entity e) {
        Integer until = UNTIL.get(e.getUUID());
        return until != null && e.getServer() != null && e.getServer().getTickCount() <= until;
    }

    /** The world is there again. */
    public static void begins(MinecraftServer server) {
        UNTIL.clear();
        CarriedStore.afterCrash(server);
    }
}
