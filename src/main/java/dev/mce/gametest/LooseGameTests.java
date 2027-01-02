package dev.mce.gametest;

import static dev.mce.gametest.PowerGameTests.over;
import static dev.mce.gametest.PowerGameTests.player;
import static dev.mce.gametest.PowerGameTests.run;

import dev.mce.runtime.physics.Bodies;
import dev.mce.runtime.power.Loosen;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Blocks that come loose (D289), with the other mod and without it. */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class LooseGameTests {
    private LooseGameTests() {}

    private static boolean got(ServerPlayer p) {
        return p.getInventory().countItem(Items.APPLE) == 1;
    }

    private static final String THEN = ",'then':[{'type':'give','item':'minecraft:apple'}]";

    /** The story goes on in either case, and in the end the blocks are where they were. */
    @GameTest(template = "empty", batch = "loose_falls", timeoutTicks = 400)
    public static void storyGoesOnAndBlocksComeBack(GameTestHelper h) {
        ServerPlayer p = player(h, "loosed");
        h.setBlock(4, 5, 4, Blocks.BARREL);
        run(p, "loosed", "{'type':'loose','name':'box','from':[4,3,4]" + THEN + "}");
        h.runAfterDelay(20, () -> h.assertTrue(h.getBlockState(new net.minecraft.core.BlockPos(4, 5, 4)).is(Blocks.BARREL) != Bodies.there(), "it has not come loose"));
        h.runAfterDelay(160, () -> {
            h.assertTrue(got(p), "the story waits for ever");
            if (Bodies.there()) {
                Vec3 at = Loosen.middle(p.serverLevel(), "loosed", "box");
                h.assertTrue(at != null && at.y < h.absoluteVec(new Vec3(0, 3.2, 0)).y, "it has not fallen: " + at);
            }
            run(p, "loosed", "{'type':'loose','off':true}");
        });
        h.runAfterDelay(220, () -> {
            h.assertBlockPresent(Blocks.BARREL, 4, 5, 4);
            over(h, p, "loosed");
        });
    }

    /** What is gone for good comes back with the story, for it was there in the beginning. */
    @GameTest(template = "empty", batch = "loose_gone", timeoutTicks = 400)
    public static void goneOnesComeBackWithTheStory(GameTestHelper h) {
        ServerPlayer p = player(h, "looser");
        h.setBlock(4, 4, 4, Blocks.GOLD_BLOCK);
        run(p, "looser", "{'type':'loose','name':'box','from':[4,2,4],'back':false,'lasts':4}");
        h.runAfterDelay(150, () -> {
            h.assertTrue(!Bodies.there() || h.getBlockState(new net.minecraft.core.BlockPos(4, 4, 4)).isAir(), "it is there again");
            over(h, p, "looser");
            h.assertBlockPresent(Blocks.GOLD_BLOCK, 4, 4, 4);
        });
    }

    /** Nothing stands there: nobody waits for what cannot come. */
    @GameTest(template = "empty", batch = "loose_none", timeoutTicks = 200)
    public static void nothingToComeLoose(GameTestHelper h) {
        ServerPlayer p = player(h, "loosen");
        run(p, "loosen", "{'type':'loose','name':'box','from':[4,4,4],'goal':[1,0,1]" + THEN + "}");
        h.runAfterDelay(40, () -> {
            h.assertTrue(got(p), "the story waits for ever");
            over(h, p, "loosen");
        });
    }
}
