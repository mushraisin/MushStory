package dev.mce.gametest;

import com.google.gson.JsonObject;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Hunted;
import dev.mce.runtime.play.Hunts;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D110: a player in a wardrobe cannot be seen, comes out before it, and does not hide when the story says no. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HuntGameTests {
    private static final String STORY = "gt:hunt";

    private HuntGameTests() {}

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void hidesInAWardrobe(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        var progress = MceServices.get().progress();
        var hide = progress.own("hide");
        BlockState s = BuiltInRegistries.BLOCK
                .get(ResourceLocation.fromNamespaceAndPath("mce", "oak_wardrobe"))
                .defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        BlockPos at = new BlockPos(1, 1, 1);
        helper.setBlock(at, s.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(at.above(), s.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        BlockPos real = helper.absolutePos(at);

        progress.own(p, new Hunted.Hide(false, List.of(), 8), STORY);
        Hunts.hide(p, real);
        helper.assertFalse(Hunts.hidden(p.getUUID()), "hides although the story forbids it");

        progress.own(p, new Hunted.Hide(true, List.of(), 8), STORY);
        Hunts.hide(p, real.above());
        helper.assertTrue(Hunts.hidden(p.getUUID()), "does not hide");
        helper.assertTrue(p.blockPosition().equals(real), "is not in the wardrobe: " + p.blockPosition());

        JsonObject out = new JsonObject();
        out.addProperty("name", "");
        out.addProperty("out", true);
        for (int i = 0; i < 12; i++) hide.tick(p.server);
        hide.onDone(p, out);
        helper.assertFalse(Hunts.hidden(p.getUUID()), "cannot come out");
        helper.assertFalse(p.blockPosition().equals(real), "is still in the wardrobe");
        helper.succeed();
    }
}
