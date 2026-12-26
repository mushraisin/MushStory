package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D114: a corridor of six blocks is gone through three times, each time a little different, and is as before afterwards. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CorridorGameTests {
    private CorridorGameTests() {}

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void goesOnAndComesBack(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var level = p.serverLevel();
        BlockPos start = helper.absolutePos(BlockPos.ZERO).above(60); // over the other tests
        for (int z = 0; z < 6; z++)
            for (int x = -2; x <= 2; x++)
                for (int y = -1; y <= 3; y++) {
                    boolean inside = Math.abs(x) < 2 && y >= 0 && y < 3;
                    var s = inside ? Blocks.AIR : Blocks.STONE_BRICKS;
                    level.setBlock(start.offset(x, y, z), s.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
        p.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0); // south
        var progress = MceServices.get().progress();
        var part = progress.own("corridor");
        String json = "{\"type\":\"corridor\",\"name\":\"gthall\",\"long\":6,"
                + "\"rounds\":[{\"from\":\"minecraft:stone_bricks\",\"to\":\"minecraft:mossy_stone_bricks\"},{}],"
                + "\"then\":[{\"type\":\"give\",\"item\":\"minecraft:clock\"}]}";
        progress.own(
                p,
                (Own) Action.CODEC
                        .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                        .getOrThrow(),
                "gthall:x");
        part.tick(p.server);
        BlockPos wall = start.offset(2, 1, 2);
        is(helper, wall, Blocks.STONE_BRICKS, "the first one");
        is(helper, wall.south(6), Blocks.MOSSY_STONE_BRICKS, "the next one is there already");
        go(p, start, 6.2);
        part.tick(p.server);
        helper.assertTrue(Math.abs(p.getZ() - start.getZ() - 0.2) < 0.01, "moved back by one: " + p.position());
        is(helper, wall, Blocks.MOSSY_STONE_BRICKS, "the second one");
        is(helper, wall.north(6), Blocks.STONE_BRICKS, "the first one is behind");
        go(p, start, -0.2);
        part.tick(p.server);
        helper.assertTrue(p.getZ() > start.getZ() + 5, "back into the first one: " + p.position());
        is(helper, wall, Blocks.STONE_BRICKS, "the first one again");
        for (int i = 0; i < 2; i++) {
            go(p, start, 6.2);
            part.tick(p.server);
        }
        is(helper, wall.south(6), Blocks.AIR, "the world is there again behind the last one");
        helper.assertTrue(p.getInventory().countItem(Items.CLOCK) == 0, "not out yet");
        go(p, start, 5.5);
        part.tick(p.server);
        helper.assertTrue(p.getInventory().countItem(Items.CLOCK) == 1, "out");
        go(p, start, 40);
        part.tick(p.server);
        is(helper, wall.north(6), Blocks.AIR, "nothing is left of it");
        is(helper, wall, Blocks.STONE_BRICKS, "it is as it was");
        for (BlockPos b : BlockPos.betweenClosed(start.offset(-2, -1, 0), start.offset(2, 3, 5)))
            level.removeBlock(b, false);
        helper.succeed();
    }

    private static void go(ServerPlayer p, BlockPos start, double z) {
        p.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + z, 0, 0);
    }

    private static void is(GameTestHelper helper, BlockPos at, Block what, String why) {
        var now = helper.getLevel().getBlockState(at);
        helper.assertTrue(now.is(what), why + ": " + now);
    }
}
