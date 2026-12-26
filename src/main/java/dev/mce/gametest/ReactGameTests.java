package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.React;
import dev.mce.data.model.React.On;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.ReactSigns;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What characters notice about players (D119). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class ReactGameTests {
    private ReactGameTests() {}

    private static React to(On what) {
        return React.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{'to':'" + what.id + "'}"))
                .getOrThrow();
    }

    /** The character looks at the player from two blocks away. */
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    @GameTest(template = "empty")
    public static void noticesWhatIsSeen(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        for (int z = 0; z < 3; z++) helper.setBlock(new BlockPos(1, 2, z), Blocks.AIR); // the roof is low
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 0));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5, 180, 0);
        npc.setYHeadRot(180);
        helper.getLevel().addFreshEntity(npc);
        helper.assertTrue(!ReactSigns.met(npc, p, to(On.WEAPON)), "an empty hand is no weapon");
        p.setItemInHand(InteractionHand.MAIN_HAND, Items.IRON_SWORD.getDefaultInstance());
        helper.assertTrue(ReactSigns.met(npc, p, to(On.WEAPON)), "does not see the sword");
        helper.assertTrue(ReactSigns.met(npc, p, to(On.AIM)), "is not aimed at");
        p.setYRot(60);
        p.setYHeadRot(60);
        helper.assertTrue(!ReactSigns.met(npc, p, to(On.AIM)), "is aimed at though the player looks away");
        npc.setYHeadRot(0);
        helper.assertTrue(!ReactSigns.met(npc, p, to(On.WEAPON)), "sees with the back of the head");
        npc.setYHeadRot(180);
        for (int y = 1; y < 4; y++) for (int x = 0; x < 3; x++) helper.setBlock(new BlockPos(x, y, 1), Blocks.STONE);
        helper.assertTrue(!ReactSigns.met(npc, p, to(On.WEAPON)), "sees through a wall");
        npc.discard();
        helper.succeed();
    }
}
