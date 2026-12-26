package dev.mce.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.runtime.play.Corner;
import dev.mce.runtime.scene.AnchorStore;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A corner of the author is the same in the window whichever way it looks in the world (D172). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class CornerGameTests {
    private static final BlockPos HERE = new BlockPos(3, 2, 3);

    private CornerGameTests() {}

    /** The block at a place of the picture, "" for none. */
    private static String at(JsonObject o, int x, int y, int z) {
        JsonArray b = o.getAsJsonArray("blocks");
        for (int i = 0; i < b.size(); i += 4)
            if (b.get(i).getAsInt() == x && b.get(i + 1).getAsInt() == y && b.get(i + 2).getAsInt() == z)
                return o.getAsJsonArray("kinds").get(b.get(i + 3).getAsInt()).getAsString();
        return "";
    }

    @GameTest(template = "empty")
    public static void looksTheSameFromEverySide(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        AnchorStore anchors = AnchorStore.get(p.server);
        for (Direction way : Direction.Plane.HORIZONTAL) {
            BlockPos counter = HERE.relative(way);
            helper.setBlock(counter, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, way));
            helper.setBlock(counter.relative(way.getClockWise()), Blocks.GOLD_BLOCK);
            Vec3 stands = helper.absoluteVec(Vec3.atBottomCenterOf(HERE));
            anchors.put(
                    "gtcorner",
                    new AnchorStore.Anchor(helper.getLevel().dimension(), stands.x, stands.y, stands.z, way.toYRot()));
            JsonObject shop = JsonParser.parseString(Corner.shop(p, Optional.of("gtcorner"))).getAsJsonObject();
            helper.assertTrue(
                    at(shop, 0, 0, 1).startsWith("minecraft:oak_stairs[facing=north"),
                    way + ": the counter is " + at(shop, 0, 0, 1));
            helper.assertTrue(at(shop, 1, 0, 1).equals("minecraft:gold_block"), way + ": right of it");
            helper.setBlock(counter, Blocks.AIR);
            helper.setBlock(counter.relative(way.getClockWise()), Blocks.AIR);
        }
        anchors.remove("gtcorner");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }
}
