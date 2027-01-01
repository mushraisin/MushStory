package dev.mce.gametest;

import com.mojang.logging.LogUtils;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The piece of land of a test is one block, and only its chunk is kept loaded. A character one step further, over the
 * border of the chunk, would stand still for good; so the land around every character of a test is kept too.
 */
@EventBusSubscriber(modid = "mce")
final class TestLand {
    /** The tests stand together, though anywhere in the world. */
    private static final int FAR = 2000;

    private TestLand() {}

    @SubscribeEvent
    static void keep(EntityJoinLevelEvent e) {
        if (!(e.getEntity() instanceof NpcEntity npc) || !(e.getLevel() instanceof ServerLevel level)) return;
        if (!(level.getServer() instanceof GameTestServer)) return;
        var near = level.getNearestPlayer(npc, -1);
        if (near != null && near.distanceTo(npc) > FAR) return; // a test may want land that is given up again
        var at = npc.chunkPosition();
        var server = level.getServer(); // not at once: the game may be going through its loaded land right now
        server.tell(new TickTask(server.getTickCount(), () -> {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setChunkForced(at.x + x, at.z + z, true);
        }));
    }

    private static final Set<GameTestInfo> READY = Collections.newSetFromMap(new WeakHashMap<>());

    /** All around is loaded before a test begins: else what it does in the first moments depends on how busy the computer is. */
    @SubscribeEvent
    static void ready(ServerTickEvent.Pre e) {
        if (!(e.getServer() instanceof GameTestServer)) return;
        Collection<GameTestInfo> all =
                ObfuscationReflectionHelper.getPrivateValue(GameTestTicker.class, GameTestTicker.SINGLETON, "testInfos");
        for (GameTestInfo t : List.copyOf(all)) {
            if (t.getStructureBlockPos() == null || !READY.add(t)) continue;
            ChunkPos at = new ChunkPos(t.getStructureBlockPos());
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++) {
                    t.getLevel().setChunkForced(at.x + x, at.z + z, true);
                    t.getLevel().getChunk(at.x + x, at.z + z);
                }
            wakes(t.getLevel(), at);
        }
    }

    /** Until those who are put there are seen and live. */
    private static void wakes(ServerLevel level, ChunkPos at) {
        long end = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < end) {
            boolean all = true;
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++)
                    all &= level.isPositionEntityTicking(new ChunkPos(at.x + x, at.z + z).getMiddleBlockPosition(0));
            if (all) return;
            level.getChunkSource().tick(() -> false, false); // with time to spare the game would unload without an end
            while (level.getChunkSource().pollTask()) {}
        }
        LogUtils.getLogger().warn("The land of a test is not awake: {}", at);
    }

    /** A player one step over the border of the chunk does not live either. */
    static void under(ServerPlayer p) {
        p.serverLevel().setChunkForced(p.chunkPosition().x, p.chunkPosition().z, true);
    }

    /** A run that does not end says whom it waits for. */
    @SubscribeEvent
    static void waits(ServerTickEvent.Post e) {
        if (!(e.getServer() instanceof GameTestServer) || e.getServer().getTickCount() % 600 != 599) return;
        Collection<GameTestInfo> all =
                ObfuscationReflectionHelper.getPrivateValue(GameTestTicker.class, GameTestTicker.SINGLETON, "testInfos");
        for (GameTestInfo t : all)
            if (!t.isDone()) LogUtils.getLogger().info("Still running: {}, began: {}", t.getTestName(), t.hasStarted());
    }
}
