package dev.mce.runtime.npc;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * The ways of a character over the ground (D164). A path begins in the middle of the block somebody stands on, so with every new
 * one the game makes them step back there first, and the body swings to and fro. Whoever can go straight on does.
 */
final class NpcWays extends GroundPathNavigation {
    NpcWays(Mob mob, Level level) {
        super(mob, level);
        setCanOpenDoors(true);
    }

    @Override
    public boolean moveTo(Path path, double speed) {
        if (path != null && path != this.path && path.getNextNodeIndex() == 0 && path.getNodeCount() > 1) {
            Vec3 at = getTempMobPos(), next = path.getEntityPosAtNode(mob, 1);
            boolean flat = path.getNode(0).y == path.getNode(1).y;
            if (flat && isClearForMovementBetween(mob, at, next, false)) path.advance();
        }
        return super.moveTo(path, speed);
    }
}
