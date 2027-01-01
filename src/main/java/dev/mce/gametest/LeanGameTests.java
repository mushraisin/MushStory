package dev.mce.gametest;

import dev.mce.MceServices;
import dev.mce.runtime.anim.Touch;
import dev.mce.runtime.npc.Leaning;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Who leans on something stands exactly at it (D164). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class LeanGameTests {
    /** The room of the template is four blocks deep, with barriers around. */
    private static final int WALL = 6;

    private LeanGameTests() {}

    private static NpcEntity npc(GameTestHelper helper, int x, int z) {
        for (int i = 0; i < 32; i++) helper.setBlock(i / 4, 0, i % 4, Blocks.STONE);
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        npc.setNpcId(ResourceLocation.fromNamespaceAndPath("leantest", "one"));
        Vec3 at = helper.absolutePos(new BlockPos(x, 1, z)).getBottomCenter();
        npc.moveTo(at.x, at.y, at.z, 0, 0);
        helper.getLevel().addFreshEntity(npc);
        return npc;
    }

    /** Leans on a wall in the east; {@code turned}: how it stands then. */
    private static void leans(GameTestHelper helper, String name, int high, float turned) {
        for (int z = 0; z < 4; z++) for (int y = 1; y <= high; y++) helper.setBlock(WALL, y, z, Blocks.STONE);
        NpcEntity npc = npc(helper, WALL - 2, 2);
        ResourceLocation anim = ResourceLocation.fromNamespaceAndPath("mce", name);
        Touch rest = Leaning.rest(anim).orElseThrow();
        helper.runAfterDelay(5, () -> Leaning.show(npc, anim, true));
        double wall = helper.absolutePos(new BlockPos(WALL, 1, 0)).getX();
        helper.succeedWhen(() -> {
            var now = npc.storyAnim();
            helper.assertTrue(now != null && now.name().equals(anim.toString()), "does not lean yet");
            double gap = (wall - npc.getX()) * 16;
            helper.assertTrue(Math.abs(gap - rest.gap()) < 0.5, "stands " + gap + " from it and not " + rest.gap());
            float off = Math.abs(Mth.wrapDegrees(npc.yBodyRot - turned));
            helper.assertTrue(off < 4, "turned " + npc.yBodyRot + " and not " + turned);
            npc.discard();
        });
    }

    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void theBackIsAtTheWall(GameTestHelper helper) {
        leans(helper, "idle_lean", 2, 90);
    }

    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void theHandsAreOnTheTable(GameTestHelper helper) {
        leans(helper, "lean_table", 1, -90);
    }

    /** Nothing to lean on is no reason to stand still. */
    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void withoutAWallItIsShownWhereTheyStand(GameTestHelper helper) {
        NpcEntity npc = npc(helper, 2, 2);
        ResourceLocation anim = ResourceLocation.fromNamespaceAndPath("mce", "lean_table");
        Vec3 was = npc.position();
        helper.runAfterDelay(5, () -> Leaning.show(npc, anim, true));
        helper.succeedWhen(() -> {
            helper.assertTrue(npc.storyAnim() != null, "shows nothing");
            helper.assertTrue(npc.position().distanceTo(was) < 0.1, "went away");
            npc.discard();
        });
    }
}
