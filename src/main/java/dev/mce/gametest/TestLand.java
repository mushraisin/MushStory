package dev.mce.gametest;

import com.mojang.logging.LogUtils;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Collection;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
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
