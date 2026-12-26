package dev.mce.gametest;

import dev.mce.data.model.Mien;
import dev.mce.runtime.anim.Miens;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What moves in the face of a player (D156). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class MienGameTests {
    private MienGameTests() {}

    @GameTest(template = "empty")
    public static void theStoryAndThePlayerBothSwitchOff(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(p.getData(Miens.OF).equals(Mien.NONE), "nothing moves until a story wants it");
        Miens.want(p, new Mien(true, true, false));
        Miens.settle(p, Mien.ALL);
        helper.assertTrue(p.getData(Miens.OF).equals(new Mien(true, true, false)), "the player wants no mouth");
        Miens.settle(p, new Mien(false, true, true));
        helper.assertTrue(p.getData(Miens.OF).equals(new Mien(false, true, false)), "the story wants no eyes either");
        Miens.want(p, Mien.ALL);
        Miens.settle(p, Mien.ALL);
        helper.assertTrue(p.getData(Miens.OF).equals(Mien.ALL), "all of it is back");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }
}
