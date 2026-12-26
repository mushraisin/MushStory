package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What characters do over and over (D221). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RoutineGameTests {
    private RoutineGameTests() {}

    private static NpcDef def(String steps) {
        return NpcDef.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString("{'name':'mce.story.gt.hi','model':{'kind':'player'},'routine':{'speed':1,'steps':["
                                + steps + "]}}"))
                .getOrThrow();
    }

    /** Its document is given by hand: what it would do by itself is off. */
    private static NpcEntity npc(GameTestHelper helper, CompoundTag was) {
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        if (was != null) npc.load(was);
        npc.setNpcId(ResourceLocation.parse("gtround:one"));
        npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        if (was == null) npc.setHome(npc.position());
        npc.setFighting(true);
        helper.getLevel().addFreshEntity(npc);
        return npc;
    }

    /** The world stays as it was: nothing piles up, and nothing is made out of nothing. */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void carriesForEver(GameTestHelper helper) {
        BlockPos crop = new BlockPos(4, 1, 1), chest = new BlockPos(1, 1, 4), table = new BlockPos(4, 1, 4);
        helper.setBlock(crop.below(), Blocks.FARMLAND);
        helper.setBlock(crop, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
        helper.setBlock(chest, Blocks.CHEST);
        helper.setBlock(table, Blocks.CRAFTING_TABLE);
        NpcDef def = def("{'how':'take','pos':[3,0.5,0]},{'how':'put','pos':[0,0.5,3]},"
                + "{'how':'put','item':'minecraft:clock','pos':[3,0.5,3]}");
        NpcEntity npc = npc(helper, null);
        int[] rounds = {0, 0};
        boolean[] carried = {false};
        helper.onEachTick(() -> {
            npc.motion().tickRound(def);
            int now = npc.motion().roundStep();
            if (now == 1 && npc.getMainHandItem().is(Items.WHEAT)) carried[0] = true;
            if (now == 0 && rounds[1] == 2) rounds[0]++;
            rounds[1] = now;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(rounds[0] >= 3, "rounds: " + rounds[0] + " step " + rounds[1]);
            helper.assertTrue(carried[0], "carried no wheat");
            helper.assertTrue(helper.getBlockState(crop).getBlock() == Blocks.WHEAT, "the crop is gone");
            helper.assertTrue(helper.getBlockState(crop).getValue(CropBlock.AGE) < 7, "it was not reaped");
            helper.assertTrue(
                    ((Container) helper.getBlockEntity(chest)).isEmpty(), "things are made out of nothing");
            int clocks = helper.getLevel()
                    .getEntitiesOfClass(
                            Display.ItemDisplay.class,
                            new net.minecraft.world.phys.AABB(helper.absolutePos(table)).inflate(1.5))
                    .size();
            helper.assertTrue(clocks == 1, "clocks on the table: " + clocks);
            npc.discard();
        });
    }

    /** The land was not loaded for a while: it is where it would have come to by then. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void goesOnWhereItWouldBe(GameTestHelper helper) {
        NpcDef def = def("{'how':'go','pos':[0,0,0],'seconds':50},{'how':'go','pos':[3,0,3],'seconds':50}");
        NpcEntity npc = npc(helper, null);
        helper.runAfterDelay(5, () -> {
            npc.motion().tickRound(def);
            CompoundTag tag = npc.saveWithoutId(new CompoundTag());
            npc.discard();
            tag.remove("UUID");
            helper.assertTrue(tag.contains("mce_step_last"), "nothing is remembered");
            tag.putLong("mce_step_since", tag.getLong("mce_step_since") - 1300);
            tag.putLong("mce_step_last", tag.getLong("mce_step_last") - 1300);
            NpcEntity again = npc(helper, tag);
            again.motion().tickRound(def);
            again.motion().tickRound(def);
            helper.assertTrue(again.motion().roundStep() == 1, "step " + again.motion().roundStep());
            again.discard();
            helper.succeed();
        });
    }
}
