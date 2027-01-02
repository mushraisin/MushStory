package dev.mce.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Power;
import dev.mce.runtime.power.Powers;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A place that is not at rest, screens and figures (D284 to D286). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class HorrorGameTests {
    private HorrorGameTests() {}

    private static int find(ServerPlayer p, String story, String json) {
        return Powers.find(p.server, story, (Power) Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow());
    }

    private static void tells(ServerPlayer p, int id, String what) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty(what, true);
        Powers.told(p, o);
    }

    private static int has(ServerPlayer p, net.minecraft.world.item.Item what) {
        return p.getInventory().countItem(what);
    }

    /** All of it happens once: the door is thrown open, then it is over and the story goes on. */
    @GameTest(template = "empty", batch = "horror_haunt", timeoutTicks = 400)
    public static void restlessOnce(GameTestHelper h) {
        ServerPlayer p = PowerGameTests.player(h, "restless");
        h.setBlock(4, 2, 4, Blocks.OAK_DOOR.defaultBlockState());
        h.setBlock(4, 3, 4, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        PowerGameTests.run(p, "restless", "{'type':'haunt','at':[3,0,3],'radius':6,'every':0,'does':['doors'],'then':[{'type':'give','item':'minecraft:apple'}]}");
        boolean[] open = {false};
        h.onEachTick(() -> open[0] |= h.getBlockState(new net.minecraft.core.BlockPos(4, 2, 4)).getOptionalValue(DoorBlock.OPEN).orElse(false));
        h.runAfterDelay(200, () -> {
            h.assertTrue(open[0], "the door stayed shut");
            h.assertTrue(has(p, Items.APPLE) == 1, "apples: " + has(p, Items.APPLE));
            PowerGameTests.over(h, p, "restless");
        });
    }

    /** Who has seen it is served once, and only once. */
    @GameTest(template = "empty", batch = "horror_tape", timeoutTicks = 200)
    public static void screenIsSeenOnce(GameTestHelper h) {
        ServerPlayer p = PowerGameTests.player(h, "screens");
        String json = "{'type':'tape','name':'tv','at':[3,0,3],'eye':[6,3,6],'aim':[3,0,3],'then':[{'type':'give','item':'minecraft:apple'}]}";
        PowerGameTests.run(p, "screens", json);
        h.runAfterDelay(20, () -> {
            int id = find(p, "screens", json);
            h.assertTrue(id >= 0, "no screen");
            h.assertTrue(has(p, Items.APPLE) == 0, "served before it was seen");
            tells(p, id, "looked");
            tells(p, id, "looked");
            h.assertTrue(has(p, Items.APPLE) == 1, "apples: " + has(p, Items.APPLE));
            PowerGameTests.run(p, "screens", "{'type':'tape','name':'tv','off':true}");
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(find(p, "screens", json) < 0, "the screen is still there");
            PowerGameTests.over(h, p, "screens");
        });
    }

    /** Figures wait until they are noticed; from far away nobody notices them. */
    @GameTest(template = "empty", batch = "horror_dolls", timeoutTicks = 200)
    public static void figuresAreNoticed(GameTestHelper h) {
        ServerPlayer p = PowerGameTests.player(h, "figures");
        String json = "{'type':'dolls','name':'d','npc':'figures:somebody','points':[[3,0,3],[4,0,3]],'count':2,'then':[{'type':'give','item':'minecraft:apple'}]}";
        PowerGameTests.run(p, "figures", json);
        h.runAfterDelay(20, () -> {
            int id = find(p, "figures", json);
            h.assertTrue(id >= 0, "no figures");
            double x = p.getX();
            p.setPos(x + 400, p.getY(), p.getZ());
            tells(p, id, "looked");
            h.assertTrue(has(p, Items.APPLE) == 0, "noticed from far away");
            p.setPos(x, p.getY(), p.getZ());
            tells(p, id, "looked");
            h.assertTrue(has(p, Items.APPLE) == 1, "apples: " + has(p, Items.APPLE));
            PowerGameTests.over(h, p, "figures");
        });
    }
}
