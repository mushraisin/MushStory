package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Characters find their way out of a house (D229). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WayGameTests {
    private static final BlockPos DOOR = new BlockPos(3, 1, 9), INNER = new BlockPos(6, 1, 5), GATE = new BlockPos(1, 1, 11);

    private WayGameTests() {}

    /** A house of two rooms with a door on the far side, and a fence with a gate round it. */
    private static void house(GameTestHelper h, Block door) {
        floor(h);
        for (int i = 0; i <= 14; i++)
            for (int[] at : new int[][] {{i, 11}, {i, 13}}) h.setBlock(new BlockPos(at[0], 1, at[1]), Blocks.OAK_FENCE);
        for (int y = 1; y <= 3; y++) {
            for (int i = 2; i <= 11; i++) {
                h.setBlock(new BlockPos(i, y, 1), Blocks.STONE);
                h.setBlock(new BlockPos(i, y, 9), Blocks.STONE);
                h.setBlock(new BlockPos(i, y, 5), Blocks.STONE);
            }
            for (int i = 1; i <= 9; i++) {
                h.setBlock(new BlockPos(2, y, i), Blocks.STONE);
                h.setBlock(new BlockPos(11, y, i), Blocks.STONE);
            }
        }
        door(h, INNER, Blocks.OAK_DOOR);
        door(h, DOOR, door);
        h.setBlock(
                GATE, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH));
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 14; x++) for (int z = 0; z <= 14; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    }

    private static void door(GameTestHelper h, BlockPos at, Block door) {
        BlockState s = door.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        h.setBlock(at, s);
        h.setBlock(at.above(), s.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static NpcEntity npc(GameTestHelper h, Vec3 at) {
        return MceServices.get()
                .npcs()
                .spawn(h.getLevel(), ResourceLocation.fromNamespaceAndPath("gt", "walker"), h.absoluteVec(at), 0);
    }

    @GameTest(template = "house", timeoutTicks = 2400)
    public static void comesOutOfTheHouse(GameTestHelper h) {
        house(h, Blocks.SPRUCE_DOOR);
        NpcEntity npc = npc(h, new Vec3(10.5, 1, 2.5));
        Vec3 to = h.absoluteVec(new Vec3(12.5, 1, 12.5));
        double floor = npc.getY();
        h.onEachTick(() -> {
            h.assertTrue(npc.getY() < floor + 0.1, "it jumps at " + h.relativeVec(npc.position()));
            if (npc.position().distanceTo(to) > 0.7) {
                npc.motion().walkTo(to, 1);
                if (h.getTick() > 680) h.fail("stands at " + h.relativeVec(npc.position()));
                return;
            }
            for (BlockPos b : new BlockPos[] {DOOR, INNER})
                h.assertFalse(h.getBlockState(b).getValue(DoorBlock.OPEN), "leaves a door open: " + b);
            h.assertFalse(h.getBlockState(GATE).getValue(FenceGateBlock.OPEN), "leaves the gate open");
            npc.discard();
            h.succeed();
        });
    }

    /** One who stands at the edge of a gate does not rub against its post. */
    @GameTest(template = "house", timeoutTicks = 400)
    public static void getsRoundThePostOfAGate(GameTestHelper h) {
        house(h, Blocks.SPRUCE_DOOR);
        NpcEntity npc = npc(h, new Vec3(1.9, 1, 11.075));
        Vec3 to = h.absoluteVec(new Vec3(12.5, 1, 12.5));
        h.onEachTick(() -> {
            if (npc.position().distanceTo(to) > 0.7) {
                npc.motion().walkTo(to, 1);
                if (h.getTick() > 160) h.fail("stands at " + h.relativeVec(npc.position()));
                return;
            }
            npc.discard();
            h.succeed();
        });
    }

    /** A cauldron in the gap of a wall is no step: the longer way leads round it. */
    @GameTest(template = "house", timeoutTicks = 600)
    public static void doesNotClimbIntoACauldron(GameTestHelper h) {
        floor(h);
        for (int x = 0; x <= 14; x++)
            for (int y = 1; y <= 3; y++) if (x != 3 && x != 11) h.setBlock(new BlockPos(x, y, 6), Blocks.STONE);
        h.setBlock(new BlockPos(3, 1, 6), Blocks.WATER_CAULDRON);
        NpcEntity npc = npc(h, new Vec3(3.5, 1, 2.5));
        Vec3 to = h.absoluteVec(new Vec3(3.5, 1, 10.5));
        double floor = npc.getY();
        h.onEachTick(() -> {
            h.assertTrue(npc.getY() < floor + 0.1, "it climbs at " + h.relativeVec(npc.position()));
            if (npc.position().distanceTo(to) > 0.7) {
                npc.motion().walkTo(to, 1);
                if (h.getTick() > 400) h.fail("stands at " + h.relativeVec(npc.position()));
                return;
            }
            npc.discard();
            h.succeed();
        });
    }

    @GameTest(template = "house", timeoutTicks = 2400)
    public static void saysThatAnIronDoorIsShut(GameTestHelper h) {
        house(h, Blocks.IRON_DOOR);
        NpcEntity npc = npc(h, new Vec3(10.5, 1, 2.5));
        Vec3 to = h.absoluteVec(new Vec3(12.5, 1, 12.5));
        h.onEachTick(() -> {
            npc.motion().walkTo(to, 1);
            h.assertTrue(h.relativeVec(npc.position()).z < 9, "went through the wall");
            if (!npc.motion().blocked()) return;
            npc.discard();
            h.succeed();
        });
    }

    /** Stairs are walked up, not jumped. */
    @GameTest(template = "house", timeoutTicks = 2400)
    public static void walksUpStairs(GameTestHelper h) {
        floor(h);
        for (int i = 0; i < 3; i++) {
            h.setBlock(
                    new BlockPos(5 + i, 1 + i, 7),
                    Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
            for (int z = 6; z <= 8; z++) h.setBlock(new BlockPos(8 + i, 3, z), Blocks.STONE);
        }
        NpcEntity npc = npc(h, new Vec3(1.5, 1, 7.5));
        Vec3 to = h.absoluteVec(new Vec3(9.5, 4, 7.5));
        h.onEachTick(() -> {
            h.assertTrue(npc.getDeltaMovement().y < 0.3, "it jumps at " + h.relativeVec(npc.position()));
            if (npc.position().distanceTo(to) > 0.7) npc.motion().walkTo(to, 1);
            else {
                npc.discard();
                h.succeed();
            }
        });
    }
}
