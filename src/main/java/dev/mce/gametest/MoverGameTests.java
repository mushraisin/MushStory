package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.runtime.scene.Movers;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Buildings that go between places (D279). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class MoverGameTests {
    private MoverGameTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper h, String story) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        MceServices.get().progress().world().restore(p.server, story); // one that failed before has left its building in this world
        Vec3 at = h.absoluteVec(new Vec3(0.5, 1, 0.5)); // places without an anchor are counted from here
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    private static void run(ServerPlayer p, String story, String json) {
        Action a = Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        Actions.run(p, List.of(a), story + ":test");
    }

    private static void over(GameTestHelper h, ServerPlayer p, String story) {
        MceServices.get().progress().world().restore(p.server, story);
        p.server.getPlayerList().remove(p);
    }

    /** A lift with an animal on it goes up by a press of its block, and down again by another one. */
    @GameTest(template = "empty", batch = "mover_lift", timeoutTicks = 400)
    public static void liftTakesWhoStandsOnIt(GameTestHelper h) {
        ServerPlayer p = player(h, "lifts");
        for (int x = 1; x <= 3; x++) for (int z = 1; z <= 3; z++) h.setBlock(x, 1, z, Blocks.OAK_PLANKS);
        h.setBlock(1, 2, 1, Blocks.LODESTONE);
        var pig = h.spawn(EntityType.PIG, new Vec3(2.5, 2, 2.5));
        run(p, "lifts", "{'type':'mover','name':'lift','from':[1,0,1],'to':[3,1,3],'stops':[{'move':[0,4,0]}],'calls':[[1,1,1]],'speed':4}");
        h.assertTrue(Movers.at(p.server, "lifts:lift") == 0, "not there");
        press(h, p, new BlockPos(1, 2, 1));
        h.assertTrue(Movers.at(p.server, "lifts:lift") == -1, "does not go");
        h.assertBlockPresent(Blocks.AIR, 2, 1, 2);
        h.runAfterDelay(100, () -> {
            h.assertTrue(Movers.at(p.server, "lifts:lift") == 1, "not up");
            h.assertBlockPresent(Blocks.OAK_PLANKS, 2, 5, 2);
            h.assertBlockPresent(Blocks.LODESTONE, 1, 6, 1);
            h.assertBlockPresent(Blocks.AIR, 2, 1, 2);
            double high = h.relativeVec(pig.position()).y;
            h.assertTrue(high > 5.9 && high < 6.3, "the pig is at " + high);
            press(h, p, new BlockPos(1, 6, 1));
        });
        h.runAfterDelay(200, () -> {
            h.assertBlockPresent(Blocks.OAK_PLANKS, 2, 1, 2);
            h.assertBlockPresent(Blocks.AIR, 2, 5, 2);
            pig.discard();
            over(h, p, "lifts");
            h.succeed();
        });
    }

    /** Sent while it is on its way: it goes on to where it was sent last, and only then something follows. */
    @GameTest(template = "empty", batch = "mover_errand", timeoutTicks = 300)
    public static void errandIsNotLost(GameTestHelper h) {
        ServerPlayer p = player(h, "errands");
        h.setBlock(1, 1, 1, Blocks.OAK_PLANKS);
        run(p, "errands", "{'type':'mover','name':'door','from':[1,0,1],'to':[1,0,1],'stops':[{'move':[0,2,0]},{'move':[0,4,0]}],'go':'now','stop':1,'speed':10}");
        run(p, "errands", "{'type':'mover','name':'door','stop':2,'then':[{'type':'give','item':'minecraft:apple'}]}");
        h.assertTrue(p.getInventory().countItem(net.minecraft.world.item.Items.APPLE) == 0, "too early");
        h.runAfterDelay(120, () -> {
            h.assertTrue(Movers.at(p.server, "errands:door") == 2, "not where it was sent");
            h.assertTrue(p.getInventory().countItem(net.minecraft.world.item.Items.APPLE) == 1, "nothing has followed");
            over(h, p, "errands");
            h.succeed();
        });
    }

    /** Redstone beside one of its blocks moves it, once for each time it begins. */
    @GameTest(template = "empty", batch = "mover_signal", timeoutTicks = 300)
    public static void signalMovesIt(GameTestHelper h) {
        ServerPlayer p = player(h, "signals");
        h.setBlock(1, 1, 1, Blocks.OAK_PLANKS);
        h.setBlock(5, 1, 5, Blocks.LODESTONE);
        run(p, "signals", "{'type':'mover','name':'door','from':[1,0,1],'to':[1,0,1],'stops':[{'move':[0,2,0]}],'calls':[[5,0,5]],'speed':10}");
        h.runAfterDelay(10, () -> h.setBlock(6, 1, 5, Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(80, () -> {
            h.assertTrue(Movers.at(p.server, "signals:door") == 1, "not moved, or moved back");
            h.setBlock(6, 1, 5, Blocks.AIR);
        });
        h.runAfterDelay(100, () -> h.setBlock(6, 1, 5, Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(170, () -> {
            h.assertTrue(Movers.at(p.server, "signals:door") == 0, "the second time does not move it");
            over(h, p, "signals");
            h.succeed();
        });
    }

    private static void press(GameTestHelper h, ServerPlayer p, BlockPos at) {
        BlockPos pos = h.absolutePos(at);
        CommonHooks.onRightClickBlock(p, InteractionHand.MAIN_HAND, pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    /** A bridge goes up around its hinge, its logs lie along it there; a new beginning lays it down. */
    @GameTest(template = "empty", batch = "mover_bridge", timeoutTicks = 300)
    public static void bridgeTiltsAroundItsHinge(GameTestHelper h) {
        ServerPlayer p = player(h, "bridges");
        for (int x = 1; x <= 5; x++) h.setBlock(new BlockPos(x, 1, 2), Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        run(p, "bridges", "{'type':'mover','name':'bridge','from':[1,0,2],'to':[5,0,2],'hinge':[1,0,2],'stops':[{'tilt':1}],'go':'now','speed':8}");
        h.runAfterDelay(80, () -> {
            for (int y = 1; y <= 5; y++) {
                h.assertBlockPresent(Blocks.OAK_LOG, 1, y, 2);
                h.assertBlockProperty(new BlockPos(1, y, 2), RotatedPillarBlock.AXIS, Direction.Axis.Y);
            }
            h.assertBlockPresent(Blocks.AIR, 4, 1, 2);
            over(h, p, "bridges");
            h.assertBlockPresent(Blocks.OAK_LOG, 4, 1, 2);
            h.assertBlockPresent(Blocks.AIR, 1, 4, 2);
            h.succeed();
        });
    }

    /** A raft lies in the water, turns on its way, and the water is whole again behind it. */
    @GameTest(template = "empty", batch = "mover_raft", timeoutTicks = 300)
    public static void raftLeavesWaterBehind(GameTestHelper h) {
        ServerPlayer p = player(h, "rafts");
        for (int x = 0; x <= 7; x++)
            for (int z = 0; z <= 7; z++) {
                h.setBlock(x, 0, z, Blocks.STONE);
                h.setBlock(x, 1, z, x == 0 || z == 0 || x == 7 || z == 7 ? Blocks.STONE : Blocks.WATER);
            }
        h.setBlock(1, 1, 1, Blocks.OAK_PLANKS);
        h.setBlock(2, 1, 1, Blocks.BIRCH_PLANKS);
        run(p, "rafts", "{'type':'mover','name':'raft','from':[1,0,1],'to':[2,0,1],'hinge':[1,0,1],'stops':[{'move':[4,0,2],'turn':1}],'go':'always','rests':2.5,'speed':6,'sound':'water'}");
        h.runAfterDelay(60, () -> run(p, "rafts", "{'type':'mover','on':false,'name':'raft'}"));
        h.runAfterDelay(100, () -> {
            h.assertBlockPresent(Blocks.WATER, 1, 1, 1);
            h.assertBlockPresent(Blocks.WATER, 2, 1, 1);
            h.assertBlockPresent(Blocks.OAK_PLANKS, 5, 1, 3);
            h.assertBlockPresent(Blocks.BIRCH_PLANKS, 5, 1, 4); // the east has come to the south
            run(p, "rafts", "{'type':'mover','name':'raft','stop':0}");
        });
        h.runAfterDelay(145, () -> {
            h.assertBlockPresent(Blocks.WATER, 5, 1, 3);
            h.assertBlockPresent(Blocks.WATER, 5, 1, 4);
            h.assertBlockPresent(Blocks.BIRCH_PLANKS, 2, 1, 1);
            over(h, p, "rafts");
            h.succeed();
        });
    }
}
