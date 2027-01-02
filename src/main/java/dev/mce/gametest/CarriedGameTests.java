package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D276: a solid piece of the world really leaves its place, and where its blocks are afterwards. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class CarriedGameTests {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt", "storm");

    private CarriedGameTests() {}

    /** A chest and a stone on it, two blocks ahead of the player, rise by three while they turn to the right. */
    private static String scene(String after) {
        return """
            { "schemaVersion": 1, "mode": "live", "duration": 6, "props": [
              { "id": "box", "blocks": { "from": [2, 0, 0], "to": [2, 1, 0] }, "solid": true, "after": "%s" } ],
              "tracks": [ { "type": "prop", "target": "box", "keys": [
                { "t": 0, "pos": [0, 0, 0] }, { "t": 5, "pos": [0, 3, 0], "rot": [0, 80, 0] } ] } ] }
            """.formatted(after);
    }

    private interface Check {
        void on(ServerLevel level, BlockPos chest);
    }

    private static void play(GameTestHelper helper, String after, boolean cut, Check during, Check then) {
        StoryRegistry registry = SceneGameTests.registry(scene(after));
        VariableStore variables = new VariableStore(() -> registry);
        Acquaintances known = new Acquaintances();
        SceneDirector director = new SceneDirector(() -> registry, variables, known);
        director.connect(new DialogueService(() -> registry, variables, known));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.moveTo(at.x, at.y, at.z, -90, 0); // forward is +x
        BlockPos chest = BlockPos.containing(at.x + 2, at.y, at.z);
        try {
            level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(chest.above(), Blocks.STONE.defaultBlockState());
            ((Container) level.getBlockEntity(chest)).setItem(3, new ItemStack(Items.DIAMOND, 7));
            director.start(ID, player, List.of(player));
            for (int i = 0; i < 3; i++) director.tick(level.getServer());
            during.on(level, chest);
            if (cut) director.stopAll(id -> true);
            for (int i = 0; i < 6; i++) director.tick(level.getServer());
            helper.assertTrue(director.activeCount() == 0, "the scene goes on");
            then.on(level, chest);
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(chest).inflate(1.5, 5, 1.5)).isEmpty(),
                    "something has fallen out");
        } finally {
            director.stopAll(id -> true);
            MceServices.get().progress().world().restore(level.getServer(), "gt");
            BlockPos.betweenClosed(chest.offset(-1, 0, -1), chest.offset(1, 5, 1))
                    .forEach(p -> {
                        net.minecraft.world.Clearable.tryClear(level.getBlockEntity(p));
                        level.removeBlock(p, false);
                    });
            player.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    private static boolean full(ServerLevel level, BlockPos chest) {
        return level.getBlockEntity(chest) instanceof Container c && c.getItem(3).is(Items.DIAMOND) && c.getItem(3).getCount() == 7;
    }

    private static void away(GameTestHelper helper, ServerLevel level, BlockPos chest) {
        helper.assertTrue(level.getBlockState(chest).isAir() && level.getBlockState(chest.above()).isAir(), "it is still there");
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void comesBackWithAllInside(GameTestHelper helper) {
        play(helper, "back", false, (l, c) -> away(helper, l, c), (l, c) -> {
            helper.assertTrue(full(l, c), "the chest is not as it was");
            helper.assertTrue(l.getBlockState(c.above()).is(Blocks.STONE), "the stone has not come back");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void landsWhereItWasBrought(GameTestHelper helper) {
        play(helper, "lands", false, (l, c) -> away(helper, l, c), (l, c) -> {
            away(helper, l, c);
            helper.assertTrue(full(l, c.above(3)), "the chest has not landed");
            helper.assertTrue(l.getBlockState(c.above(4)).is(Blocks.STONE), "the stone has not landed");
            helper.assertTrue(
                    l.getBlockState(c.above(3)).getValue(net.minecraft.world.level.block.ChestBlock.FACING)
                            == net.minecraft.core.Direction.EAST,
                    "the chest has not turned with it");
            MceServices.get().progress().world().restore(l.getServer(), "gt");
            helper.assertTrue(full(l, c) && l.getBlockState(c.above(3)).isAir(), "a new beginning does not undo it");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void stoppedItIsWhereItWas(GameTestHelper helper) {
        play(helper, "gone", true, (l, c) -> away(helper, l, c), (l, c) ->
                helper.assertTrue(full(l, c), "stopped by an author, the chest is not back"));
    }
}
