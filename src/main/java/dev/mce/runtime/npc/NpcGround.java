package dev.mce.runtime.npc;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where a character can walk (D229). The game takes every block that is not a full cube for free, unless the block says
 * otherwise, so its creatures walk against the chairs, tables and shelves of other mods. Here the real shape counts.
 */
final class NpcGround extends WalkNodeEvaluator {
    /** What a body needs around the middle of a block, and how high it steps without a jump. */
    private static final double HALF = 0.28, STEP = 0.61, TALL = 1.78;

    private static final VoxelShape MIDDLE = Shapes.box(0.5 - HALF, 0, 0.5 - HALF, 0.5 + HALF, 1, 0.5 + HALF);
    /** A block one can stand on although it is lower than a cube; a table has air between its legs. */
    private static final VoxelShape SOLID = Shapes.box(0.05, 0.05, 0.05, 0.95, 0.8, 0.95);

    private static final VoxelShape LID = Shapes.box(0.3, 0.8, 0.3, 0.7, 1, 0.7);

    /** Blocks they could not get into although they should, until which tick. */
    private final Map<BlockPos, Long> shut = new HashMap<>();

    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    void shut(BlockPos pos, long until) {
        shut.put(pos.immutable(), until);
    }

    void clean(long now) {
        shut.values().removeIf(t -> t < now);
    }

    void forget() {
        shut.clear();
    }

    private NpcEntity npc() {
        return mob instanceof NpcEntity n ? n : null;
    }

    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        at.set(x, y, z);
        if (!shut.isEmpty() && shut.containsKey(at)) return PathType.BLOCKED;
        BlockState s = context.getBlockState(at);
        if (!s.isAir() && Passage.is(s)) {
            if (Passage.open(s)) return PathType.DOOR_OPEN;
            NpcEntity n = npc();
            return n == null || n.doors.opens(s) ? PathType.DOOR_WOOD_CLOSED : PathType.DOOR_IRON_CLOSED;
        }
        PathType usual = super.getPathType(context, x, y, z);
        if (usual != PathType.OPEN && usual != PathType.WALKABLE) return usual;
        at.set(x, y, z);
        if (!s.isAir()) {
            VoxelShape shape = s.getCollisionShape(context.level(), at);
            if (!shape.isEmpty() && Shapes.joinIsNotEmpty(shape, MIDDLE, BooleanOp.AND)) {
                double top = shape.max(Direction.Axis.Y);
                if (top > 1.05) return PathType.FENCE;
                if (top > 0.2) return PathType.BLOCKED;
            }
        }
        if (usual == PathType.WALKABLE) return hollow(context, x, y - 1, z) ? PathType.BLOCKED : usual;
        return floor(context, x, y - 1, z) ? PathType.WALKABLE : usual;
    }

    /** A cauldron, a hopper: as high as a cube, but whoever steps on it stands in it. */
    private boolean hollow(PathfindingContext context, int x, int y, int z) {
        BlockState s = context.getBlockState(at.set(x, y, z));
        if (s.isAir() || Passage.is(s)) return false;
        VoxelShape shape = s.getCollisionShape(context.level(), at);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.9 && !Shapes.joinIsNotEmpty(shape, LID, BooleanOp.AND);
    }

    /** A block the game would let them fall through: low ones and those almost as high as a cube carry them. */
    private boolean floor(PathfindingContext context, int x, int y, int z) {
        BlockState s = context.getBlockState(at.set(x, y, z));
        if (s.isAir() || Passage.is(s)) return false;
        VoxelShape shape = s.getCollisionShape(context.level(), at);
        if (shape.isEmpty() || !Shapes.joinIsNotEmpty(shape, MIDDLE, BooleanOp.AND)) return false;
        double top = shape.max(Direction.Axis.Y);
        if (top < 0.05 || top > 1.05) return false;
        return top <= STEP || !Shapes.joinIsNotEmpty(SOLID, shape, BooleanOp.ONLY_FIRST);
    }

    @Override
    protected boolean isNeighborValid(Node neighbor, Node node) {
        return super.isNeighborValid(neighbor, node) && free(node, neighbor);
    }

    @Override
    protected boolean isDiagonalValid(Node root, Node xNode, Node zNode) {
        return super.isDiagonalValid(root, xNode, zNode) && free(root, xNode) && free(root, zNode);
    }

    /** Nothing thin stands between two blocks: a screen, half a wall, the side of a cupboard. */
    private boolean free(Node a, Node b) {
        double low = Math.max(getFloorLevel(new BlockPos(a.x, a.y, a.z)), getFloorLevel(new BlockPos(b.x, b.y, b.z)));
        AABB body = new AABB(
                Math.min(a.x, b.x) + 0.5 - HALF,
                low + STEP,
                Math.min(a.z, b.z) + 0.5 - HALF,
                Math.max(a.x, b.x) + 0.5 + HALF,
                low + TALL,
                Math.max(a.z, b.z) + 0.5 + HALF);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int top = (int) Math.floor(body.maxY);
        for (int y = (int) Math.floor(body.minY); y <= top; y++)
            if (hits(p.set(a.x, y, a.z), body) || hits(p.set(b.x, y, b.z), body)) return false;
        return true;
    }

    private boolean hits(BlockPos p, AABB body) {
        BlockState s = currentContext.getBlockState(p);
        if (s.isAir() || Passage.is(s)) return false;
        VoxelShape shape = s.getCollisionShape(currentContext.level(), p);
        if (shape.isEmpty()) return false;
        for (AABB b : shape.toAabbs()) if (b.move(p).intersects(body)) return true;
        return false;
    }
}
