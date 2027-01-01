package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Characters use what stands in the world (D118). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class ErrandGameTests {
    private ErrandGameTests() {}

    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    private static NpcEntity npc(GameTestHelper helper, ServerPlayer p, String who) {
        p.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        npc.setNpcId(ResourceLocation.parse(who));
        npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.5, 0, 0);
        helper.getLevel().addFreshEntity(npc);
        return npc;
    }

    /** What is to be seen when something does not happen. */
    private static String what(GameTestHelper helper, NpcEntity npc, ServerPlayer p, BlockPos at) {
        StringBuilder land = new StringBuilder();
        for (int y = 0; y < 3; y++)
            for (int z = 0; z < 4; z++) {
                land.append(z == 0 ? " /" : " ");
                for (int x = 0; x < 8; x++) land.append(helper.getBlockState(new BlockPos(x, y, z)).isAir() ? '.' : '#');
            }
        return "at " + helper.relativeVec(npc.position()) + " player " + helper.relativeVec(p.position()) + (p.isDeadOrDying() ? " dead" : "") + (npc.isRemoved() ? " gone" : "")
                + " talks " + npc.talkingTo + " directed " + (npc.directed != null) + " " + helper.getBlockState(at) + land;
    }

    /** {@code steps} are counted from the player. */
    private static void begin(ServerPlayer p, String who, String steps, String then) {
        MceServices.get()
                .progress()
                .own(
                        p,
                        (Own) Action.CODEC
                                .parse(
                                        JsonOps.INSTANCE,
                                        JsonParser.parseString("{'type':'errand','npc':'" + who + "','steps':[" + steps
                                                + "],'then':[" + then + "]}"))
                                .getOrThrow(),
                        who);
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void sitsOnTheChair(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        NpcEntity npc = npc(helper, p, "gterrand:sits");
        BlockPos chair = new BlockPos(2, 1, 2);
        helper.setBlock(chair, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        begin(p, "gterrand:sits", "{'pos':[1,0.5,1]}", "{'type':'give','item':'minecraft:stick'}");
        helper.succeedWhen(() -> {
            var seat = helper.absolutePos(chair).getBottomCenter();
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "not there yet");
            helper.assertTrue(
                    npc.position().distanceTo(seat) < 0.3, "beside the chair: " + npc.position() + " " + seat);
            helper.assertTrue(Math.abs(npc.getYRot() - 90) < 1, "looks to the front: " + npc.getYRot());
            helper.assertTrue(
                    npc.storyAnim() != null && npc.storyAnim().toString().contains("sit_chair"),
                    "sits: " + npc.storyAnim());
            MceServices.get().progress().own("errand").stop(p, "gterrand:sits");
            helper.assertTrue(!npc.isNoGravity() && !npc.noPhysics, "is let go");
            npc.discard();
        });
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void lightsTheFireAndTheStoryPutsItOut(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        NpcEntity npc = npc(helper, p, "gterrandfire:cook");
        BlockPos fire = new BlockPos(3, 1, 1);
        helper.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        begin(p, "gterrandfire:cook", "{'pos':[2,0.5,0]}", "{'type':'give','item':'minecraft:stick'}");
        helper.succeedWhen(() -> {
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "not done yet");
            helper.assertBlockProperty(fire, CampfireBlock.LIT, true);
            helper.assertTrue(npc.getMainHandItem().isEmpty(), "still holds the lighter");
            MceServices.get().progress().world().restore(p.server, "gterrandfire");
            helper.assertBlockProperty(fire, CampfireBlock.LIT, false);
            npc.discard();
        });
    }

    /** What was put down lies there, and is gone when the story begins anew. */
    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void putsAThingDown(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        NpcEntity npc = npc(helper, p, "gterrandput:one");
        BlockPos table = new BlockPos(3, 1, 1);
        helper.setBlock(table, Blocks.CRAFTING_TABLE);
        begin(
                p,
                "gterrandput:one",
                "{'how':'put','pos':[2,0.5,0],'item':'minecraft:clock'}",
                "{'type':'give','item':'minecraft:stick'}");
        AABB over = new AABB(helper.absolutePos(table)).inflate(0.5, 1, 0.5);
        helper.succeedWhen(() -> {
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "not done yet");
            helper.assertTrue(lying(helper, over) == 1, "does not lie there: " + lying(helper, over));
            helper.assertTrue(npc.getMainHandItem().isEmpty(), "still in the hand");
            MceServices.get().progress().world().restore(p.server, "gterrandput");
            helper.assertTrue(lying(helper, over) == 0, "still lies there");
            npc.discard();
        });
    }

    private static int lying(GameTestHelper helper, AABB where) {
        return helper.getLevel()
                .getEntities(EntityType.ITEM_DISPLAY, where, e -> !e.isRemoved())
                .size();
    }

    /** It is taken away again by the one who put it there. */
    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void takesItBack(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        NpcEntity npc = npc(helper, p, "gterrandtake:one");
        BlockPos table = new BlockPos(3, 1, 1);
        helper.setBlock(table, Blocks.CRAFTING_TABLE);
        begin(
                p,
                "gterrandtake:one",
                "{'how':'put','pos':[2,0.5,0],'item':'minecraft:clock'},{'how':'take','pos':[2,0.5,0]}",
                "{'type':'give','item':'minecraft:stick'}");
        AABB over = new AABB(helper.absolutePos(table)).inflate(0.5, 1, 0.5);
        helper.succeedWhen(() -> {
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "not done yet");
            helper.assertTrue(lying(helper, over) == 0, "still lies there");
            helper.assertBlockPresent(Blocks.CRAFTING_TABLE, table);
            npc.discard();
        });
    }

    /** A lamp of the world goes into the hand and to the player, with its name; a new beginning puts it back. */
    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "errand_lamp", timeoutTicks = 2400) // its floor is wider than its piece of land
    public static void bringsTheLampThatStoodThere(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        NpcEntity npc = npc(helper, p, "gterrandfetch:one");
        BlockPos lamp = new BlockPos(6, 1, 1);
        for (int x = 0; x < 8; x++) for (int z = 0; z < 4; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        helper.setBlock(lamp, Blocks.LANTERN);
        begin(p, "gterrandfetch:one", "{'how':'take','pos':[5,0.5,0]}", "{'type':'give','item':'minecraft:stick'}");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "not taken yet: " + what(helper, npc, p, lamp)))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertBlockPresent(Blocks.AIR, lamp);
                    helper.assertTrue(npc.getMainHandItem().is(Items.LANTERN), "does not keep it: " + npc.getMainHandItem());
                    begin(p, "gterrandfetch:one", "{'how':'give'}", "{'type':'give','item':'minecraft:stick'}");
                })
                .thenWaitUntil(() -> helper.assertTrue(p.getInventory().countItem(Items.STICK) == 2, "not given yet"))
                .thenExecute(() -> {
                    helper.assertTrue(p.getInventory().countItem(Items.LANTERN) == 1, "the player has none");
                    helper.assertTrue(npc.getMainHandItem().isEmpty(), "still in the hand");
                    MceServices.get().progress().world().restore(p.server, "gterrandfetch");
                    helper.assertBlockPresent(Blocks.LANTERN, lamp);
                    npc.discard();
                })
                .thenSucceed();
    }

    /** Two players share one character: when the story of both begins anew, it stands up. */
    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void standsUpWhenBothBeginAnew(GameTestHelper helper) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel(), b = helper.makeMockServerPlayerInLevel();
        String who = "gterrandtwo:one";
        NpcEntity npc = npc(helper, a, who);
        b.setGameMode(GameType.SURVIVAL);
        b.moveTo(a.position());
        BlockPos chair = new BlockPos(2, 1, 2);
        helper.setBlock(chair, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        for (ServerPlayer p : new ServerPlayer[] {a, b})
            begin(p, who, "{'pos':[1,0.5,1]}", "{'type':'give','item':'minecraft:stick'}");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(b.getInventory().countItem(Items.STICK) == 1, "not there yet"))
                .thenExecute(() -> MceServices.get().progress().own("errand").forget(a, "gterrandtwo"))
                .thenIdle(3)
                .thenExecute(() -> MceServices.get().progress().own("errand").forget(b, "gterrandtwo"))
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(npc.storyAnim() == null, "still sits: " + npc.storyAnim());
                    helper.assertTrue(!npc.isNoGravity() && !npc.noPhysics, "is not let go");
                    npc.discard();
                })
                .thenSucceed();
    }
}
