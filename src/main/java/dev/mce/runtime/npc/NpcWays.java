package dev.mce.runtime.npc;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The ways of a character over the ground (D164, D229). A path begins in the middle of the block somebody stands on, so with
 * every new path they would step back there first, and the body swings to and fro. Whoever can go straight on does.
 */
final class NpcWays extends GroundPathNavigation {
    /** How far a way may lead, and how much of the land is looked at: a house with rooms takes more than a meadow. */
    private static final float NEAR = 48, FAR = 112;

    /** So long at most they go to the very middle of a block before the next one is their aim. */
    private static final int HOLDS = 20;

    private int held, heldAt = -1;

    NpcWays(Mob mob, Level level) {
        super(mob, level);
        setCanOpenDoors(true);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new NpcGround();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    NpcGround ground() {
        return (NpcGround) nodeEvaluator;
    }

    /** A new way there, whatever the old one was; {@code wide} looks all around for one, which takes longer. */
    Path find(BlockPos to, boolean wide) {
        path = null;
        ground().clean(level.getGameTime());
        setMaxVisitedNodesMultiplier(wide ? 10 : 2);
        Path found = createPath(Set.of(floor(to)), 8, false, 0, wide ? FAR : NEAR);
        resetMaxVisitedNodesMultiplier();
        return found;
    }

    /** Where somebody stands who is there: under a jump, on a chair or a stair. */
    private BlockPos floor(BlockPos to) {
        BlockPos.MutableBlockPos at = to.mutable();
        for (int i = 0; i < 2 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty() && !Passage.is(level.getBlockState(at)); i++)
            at.move(0, 1, 0);
        for (int i = 0; i < 12; i++) {
            BlockPos under = at.below();
            if (!level.getBlockState(under).getCollisionShape(level, under).isEmpty()) break;
            at.move(0, -1, 0);
        }
        return at.immutable();
    }

    @Override
    public boolean moveTo(Path path, double speed) {
        if (path != this.path) heldAt = -1;
        if (path != null && path != this.path && path.getNextNodeIndex() == 0 && path.getNodeCount() > 1) {
            Vec3 at = getTempMobPos(), next = path.getEntityPosAtNode(mob, 1);
            boolean flat = path.getNode(0).y == path.getNode(1).y;
            if (flat && canMoveDirectly(at, next)) path.advance();
        }
        return super.moveTo(path, speed);
    }

    /** The game takes a block for reached at its edge. From there the post of a gate or a corner can be in the way, so the middle comes first. */
    @Override
    protected void followThePath() {
        Path way = path;
        int was = way.getNextNodeIndex();
        super.followThePath();
        if (path != way || way.isDone() || way.getNextNodeIndex() <= was) return;
        Vec3 at = getTempMobPos(), middle = way.getEntityPosAtNode(mob, was);
        double left = Math.hypot(middle.x - at.x, middle.z - at.z);
        if (left < 0.2 + mob.getDeltaMovement().horizontalDistance() || canMoveDirectly(at, way.getNextEntityPos(mob))) return;
        held = heldAt == was ? held + 1 : 0;
        heldAt = was;
        if (held < HOLDS) way.setNextNodeIndex(was);
    }

    /** With the whole body, not only along a line. */
    @Override
    protected boolean canMoveDirectly(Vec3 from, Vec3 to) {
        double far = Math.hypot(to.x - from.x, to.z - from.z);
        double half = mob.getBbWidth() / 2 - 0.02, low = Math.max(from.y, to.y) + 0.61;
        int steps = Math.max(1, (int) Math.ceil(far / 0.25));
        for (int i = 1; i <= steps; i++) {
            Vec3 p = from.lerp(to, i / (double) steps);
            AABB body = new AABB(p.x - half, low, p.z - half, p.x + half, low + mob.getBbHeight() - 0.65, p.z + half);
            if (!level.noCollision(mob, body)) return false;
        }
        return true;
    }
}
