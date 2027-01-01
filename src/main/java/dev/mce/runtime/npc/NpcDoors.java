package dev.mce.runtime.npc;

import dev.mce.data.model.NpcDef;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/** Characters open the doors and gates on their way and close them behind (D88, D229). */
final class NpcDoors {
    private static final double OPENS = 1.9, SHUTS = 1.7;

    private final NpcEntity npc;
    private final Set<BlockPos> opened = new HashSet<>();

    NpcDoors(NpcEntity npc) {
        this.npc = npc;
    }

    /** Whether they would open it at all. */
    boolean opens(BlockState s) {
        NpcDef.Doors how = npc.def().map(NpcDef::doors).orElse(NpcDef.Doors.USUAL);
        return how == NpcDef.Doors.ALL || how == NpcDef.Doors.USUAL && !Passage.locked(s);
    }

    /** Every tick, whoever sends them: a talk, their day, a companion's way, a chase. */
    void tick() {
        if (!opened.isEmpty())
            opened.removeIf(at -> {
                if (near(at, SHUTS) || inTheWay(at)) return false;
                Passage.set(npc, at, false);
                return true;
            });
        Path way = npc.getNavigation().getPath();
        if (way == null || way.isDone()) return;
        int next = way.getNextNodeIndex();
        for (int i = Math.max(0, next - 1); i < Math.min(next + 2, way.getNodeCount()); i++) {
            BlockPos at = way.getNodePos(i);
            if (near(at, OPENS)) open(at);
        }
    }

    private void open(BlockPos at) {
        BlockState s = npc.level().getBlockState(at);
        if (!Passage.is(s) || Passage.open(s) || !opens(s)) return;
        Passage.set(npc, at, true);
        opened.add(at.immutable());
        // the other leaf of a double door
        if (!(s.getBlock() instanceof DoorBlock)) return;
        var side = s.getValue(DoorBlock.FACING).getClockWise();
        for (BlockPos b : new BlockPos[] {at.relative(side), at.relative(side.getOpposite())}) {
            BlockState o = npc.level().getBlockState(b);
            if (!o.is(s.getBlock())
                    || o.getValue(DoorBlock.OPEN)
                    || o.getValue(DoorBlock.FACING) != s.getValue(DoorBlock.FACING)
                    || o.getValue(DoorBlock.HINGE) == s.getValue(DoorBlock.HINGE)) continue;
            Passage.set(npc, b, true);
            opened.add(b.immutable());
        }
    }

    /** They stand before a leaf that is in the way although it counts as open, or the other way round: it is turned. */
    boolean turn() {
        for (BlockPos at : BlockPos.betweenClosed(
                npc.blockPosition().offset(-1, 0, -1), npc.blockPosition().offset(1, 0, 1))) {
            BlockState s = npc.level().getBlockState(at);
            if (!Passage.is(s) || !opens(s) || !near(at, 1.3)) continue;
            Passage.set(npc, at.immutable(), !Passage.open(s));
            return true;
        }
        return false;
    }

    private boolean inTheWay(BlockPos at) {
        return !npc.level()
                .getEntitiesOfClass(LivingEntity.class, new AABB(at).inflate(0.5, 0.2, 0.5), e -> e != npc && !e.isSpectator())
                .isEmpty();
    }

    private boolean near(BlockPos at, double far) {
        return npc.position().distanceToSqr(at.getX() + 0.5, npc.getY(), at.getZ() + 0.5) < far * far
                && Math.abs(at.getY() - npc.getY()) < 2.5;
    }
}
