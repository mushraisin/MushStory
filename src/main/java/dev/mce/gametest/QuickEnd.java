package dev.mce.gametest;

import java.util.List;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Every test has its own player, and all of them together leave much land half made. The game gives that work what is
 * left of a thousandth of a second at a time when it closes, which is nothing, and so never ends. Here it is done before.
 */
@EventBusSubscriber(modid = "mce")
public final class QuickEnd {
    private static final long LONGEST = 60_000;

    private QuickEnd() {}

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        if (!(e.getServer() instanceof GameTestServer server)) return;
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers()))
            p.connection.disconnect(Component.literal("The tests are over"));
        long end = System.currentTimeMillis() + LONGEST;
        while (works(server) && System.currentTimeMillis() < end)
            for (ServerLevel level : server.getAllLevels()) {
                ServerChunkCache land = level.getChunkSource();
                land.removeTicketsOnClosing();
                land.tick(() -> true, false);
                while (land.pollTask() && System.currentTimeMillis() < end) {}
            }
    }

    private static boolean works(GameTestServer server) {
        for (ServerLevel level : server.getAllLevels()) if (level.getChunkSource().chunkMap.hasWork()) return true;
        return false;
    }
}
