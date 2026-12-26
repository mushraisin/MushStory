package dev.mce.runtime.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;

/** Characters open the doors on their way and close them behind (D88). */
final class NpcDoors {
    private final NpcEntity npc;
    private BlockPos opened;

    NpcDoors(NpcEntity npc) {
        this.npc = npc;
    }

    void tick() {
        if (opened != null && !near(opened, 1.6)) {
            set(opened, false);
            opened = null;
        }
        Path way = npc.getNavigation().getPath();
        if (way == null || way.isDone()) return;
        int next = way.getNextNodeIndex();
        for (int i = Math.max(0, next - 1); i < Math.min(next + 2, way.getNodeCount()); i++) {
            BlockPos at = way.getNodePos(i);
            BlockState s = npc.level().getBlockState(at);
            if (!near(at, 1.8) || !DoorBlock.isWoodenDoor(s) || s.getValue(DoorBlock.OPEN)) continue;
            if (opened != null && !opened.equals(at)) set(opened, false);
            set(at, true);
            opened = at.immutable();
            return;
        }
    }

    private boolean near(BlockPos at, double far) {
        return npc.position().distanceToSqr(at.getX() + 0.5, npc.getY(), at.getZ() + 0.5) < far * far;
    }

    private void set(BlockPos at, boolean open) {
        BlockState s = npc.level().getBlockState(at);
        if (s.getBlock() instanceof DoorBlock d) d.setOpen(npc, npc.level(), s, at, open);
    }
}
