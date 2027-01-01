package dev.mce.runtime.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Doors and gates a character can open, those of other mods too (D229). */
public final class Passage {
    private Passage() {}

    /** Something in a wall that opens: a door or a gate, no trapdoor. */
    public static boolean is(BlockState s) {
        if (!s.hasProperty(BlockStateProperties.OPEN) || s.getBlock() instanceof TrapDoorBlock) return false;
        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock) return true;
        if (s.is(BlockTags.DOORS) || s.is(BlockTags.FENCE_GATES)) return true;
        String name = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return !name.contains("trapdoor") && (name.contains("door") || name.contains("gate"));
    }

    public static boolean open(BlockState s) {
        return s.getValue(BlockStateProperties.OPEN);
    }

    /** Only a lever or a button opens it. */
    public static boolean locked(BlockState s) {
        return s.getBlock() instanceof DoorBlock d && !d.type().canOpenByHand();
    }

    static void set(NpcEntity npc, BlockPos at, boolean open) {
        Level level = npc.level();
        BlockState s = level.getBlockState(at);
        if (!is(s) || open(s) == open) return;
        if (s.getBlock() instanceof DoorBlock d) {
            d.setOpen(npc, level, s, at, open);
            return;
        }
        level.setBlock(at, s.setValue(BlockStateProperties.OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            boolean low = s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
            BlockPos other = low ? at.above() : at.below();
            BlockState o = level.getBlockState(other);
            if (o.is(s.getBlock()) && open(o) != open)
                level.setBlock(
                        other,
                        o.setValue(BlockStateProperties.OPEN, open),
                        Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
        }
        boolean gate = s.getBlock() instanceof FenceGateBlock;
        level.playSound(
                null,
                at,
                gate
                        ? open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE
                        : open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
                SoundSource.BLOCKS,
                1,
                0.9f + level.random.nextFloat() * 0.1f);
    }
}
