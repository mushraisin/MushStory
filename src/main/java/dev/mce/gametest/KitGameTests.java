package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.trigger.BlockUse;
import dev.mce.runtime.trigger.TriggerService;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D42: a click on a block in the shape of a trigger opens an iron door, every time; other blocks are left alone. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KitGameTests {
    private static final String TRIGGER = """
            { "schemaVersion": 1, "when": "use", "repeat": "always", "anchor": "gt_lock",
              "shape": { "box": { "min": [-0.5, 0, -0.5], "max": [0.5, 1, 0.5] } },
              "actions": [ { "type": "door", "pos": [0, 0, 0], "anchor": "gt_lock" } ] }
            """;

    private KitGameTests() {}

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void clickOnABlockOpensTheDoor(GameTestHelper helper) {
        StoryRegistry r = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY)
                .load(
                        List.of(new RawFile(
                                ResourceLocation.parse("gt:lock"),
                                FileKind.TRIGGER,
                                RawFile.Origin.DATAPACK,
                                "gametest",
                                Optional.of(JsonParser.parseString(TRIGGER)),
                                Optional.empty())),
                        1);
        helper.assertTrue(
                r.triggers().size() == 1,
                "test trigger did not load: " + r.report().issues());
        BlockUse use = new BlockUse(new TriggerService(() -> r, p -> false, p -> false));
        BlockPos low = new BlockPos(1, 2, 1), at = helper.absolutePos(low);
        var door = Blocks.IRON_DOOR.defaultBlockState();
        helper.setBlock(low.below(), Blocks.STONE);
        helper.getLevel().setBlock(at, door, 2);
        helper.getLevel().setBlock(at.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        AnchorStore anchors = AnchorStore.get(p.server);
        try {
            anchors.put(
                    "gt_lock",
                    new AnchorStore.Anchor(p.level().dimension(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0));
            helper.assertTrue(!click(use, p, at.below()), "a block outside the shape was taken");
            for (int i = 0; i < 2; i++) {
                helper.assertTrue(click(use, p, at), "the click went on to the block");
                helper.assertBlockProperty(low, DoorBlock.OPEN, true);
                helper.assertBlockProperty(low.above(), DoorBlock.OPEN, true);
                ((DoorBlock) Blocks.IRON_DOOR).setOpen(null, helper.getLevel(), helper.getBlockState(low), at, false);
            }
        } finally {
            anchors.remove("gt_lock");
            p.server.getPlayerList().remove(p);
        }
        helper.succeed();
    }

    private static boolean click(BlockUse use, ServerPlayer p, BlockPos at) {
        var hit = new BlockHitResult(at.getCenter(), Direction.UP, at, false);
        var e = new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, at, hit);
        use.onUse(e);
        return e.isCanceled();
    }
}
