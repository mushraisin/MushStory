package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Unwatched;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D112: a door shuts behind the back of a player, not before their eyes, and is open again after the story. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UnseenGameTests {
    private UnseenGameTests() {}

    @GameTest(batch = "unseen", template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void doorShutsBehind(GameTestHelper helper) {
        // players left by other tests would look at the door
        var players = helper.getLevel().getServer().getPlayerList();
        List.copyOf(players.getPlayers()).forEach(players::remove);
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var progress = MceServices.get().progress();
        var unseen = progress.own("unseen");
        BlockPos at = new BlockPos(1, 1, 0);
        BlockState door = Blocks.OAK_DOOR
                .defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(BlockStateProperties.OPEN, true);
        helper.setBlock(at.below(), Blocks.STONE);
        p.serverLevel().setBlock(helper.absolutePos(at), door, 2 | 16);
        p.serverLevel()
                .setBlock(
                        helper.absolutePos(at.above()),
                        door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                        2 | 16);
        BlockPos stand = helper.absolutePos(at).south(3);
        p.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 180, 0); // looks north, at the door
        progress.own(
                p,
                new Unwatched.Unseen(
                        true,
                        "door",
                        Unwatched.Does.SHUT,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        16,
                        0,
                        1,
                        Optional.empty(),
                        List.of()),
                "gtunseen:door");
        for (int i = 0; i < 20; i++) unseen.tick(p.server);
        helper.assertBlockProperty(at, BlockStateProperties.OPEN, true);
        p.setYRot(0);
        for (int i = 0; i < 20; i++) unseen.tick(p.server);
        helper.assertBlockProperty(at, BlockStateProperties.OPEN, false);
        helper.assertBlockProperty(at.above(), BlockStateProperties.OPEN, false);
        progress.world().restore(p.server, "gtunseen");
        helper.assertBlockProperty(at, BlockStateProperties.OPEN, true);
        helper.succeed();
    }
}
