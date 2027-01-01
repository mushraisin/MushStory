package dev.mce.gametest;

import java.util.List;
import net.minecraft.gametest.framework.GameTestBatchFactory;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Every test has its own player, and all of them together leave much land half made. The game gives that work what is
 * left of a thousandth of a second at a time when it closes, which is nothing, and so never ends. Here it is done before.
 */
@EventBusSubscriber(modid = "mce")
public final class QuickEnd {
    private static final long LONGEST = 30_000;
    /** So much land around each of more than a hundred players is enough; with the usual 10 it was 55 000 chunks. */
    private static final int SEES = 4;

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("MCE tests");

    private QuickEnd() {}

    /** While one thing is worked on only its tests are run: parts of their names in {@code MCE_ONLY}, with commas. */
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) throws ReflectiveOperationException {
        if (e.getServer() instanceof GameTestServer s) {
            s.getPlayerList().setViewDistance(SEES);
            s.getPlayerList().setSimulationDistance(SEES);
        }
        String only = System.getenv("MCE_ONLY");
        if (only == null || only.isBlank() || !(e.getServer() instanceof GameTestServer server)) return;
        List<String> names = List.of(only.toLowerCase(java.util.Locale.ROOT).split(","));
        var all = GameTestServer.class.getDeclaredField("testBatches");
        all.setAccessible(true);
        var tests = GameTestRegistry.getAllTestFunctions().stream()
                .filter(t -> names.stream().anyMatch(t.testName().toLowerCase(java.util.Locale.ROOT)::contains))
                .toList();
        all.set(server, new java.util.ArrayList<>(GameTestBatchFactory.fromTestFunction(tests, server.overworld())));
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        if (!(e.getServer() instanceof GameTestServer server)) return;
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers()))
            p.connection.disconnect(Component.literal("The tests are over"));
        for (ServerLevel level : server.getAllLevels()) // what TestLand has kept
            for (long at : level.getForcedChunks().toLongArray())
                level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(at), net.minecraft.world.level.ChunkPos.getZ(at), false);
        long end = System.currentTimeMillis() + LONGEST;
        while (works(server) && System.currentTimeMillis() < end)
            for (ServerLevel level : server.getAllLevels()) {
                ServerChunkCache land = level.getChunkSource();
                land.removeTicketsOnClosing();
                long now = System.currentTimeMillis() + 100; // what is still being written is put back into the same queue
                land.tick(() -> System.currentTimeMillis() < now, false);
                while (land.pollTask() && System.currentTimeMillis() < end) {}
            }
        if (works(server)) leave(server);
    }

    /** The game would wait for ever. Every test is over and told by now, and nobody needs this world again. */
    private static void leave(GameTestServer server) {
        int failed = 1;
        try {
            var all = GameTestServer.class.getDeclaredField("testTracker");
            all.setAccessible(true);
            failed = ((MultipleTestTracker) all.get(server)).getFailedRequiredCount();
        } catch (ReflectiveOperationException | NullPointerException x) {
            LOG.error("The result of the tests is not known", x);
        }
        LOG.warn("The land of the tests is not done, left without it; failed: {}", failed);
        org.apache.logging.log4j.LogManager.shutdown();
        Runtime.getRuntime().halt(failed);
    }

    private static boolean works(GameTestServer server) {
        for (ServerLevel level : server.getAllLevels()) if (level.getChunkSource().chunkMap.hasWork()) return true;
        return false;
    }
}
