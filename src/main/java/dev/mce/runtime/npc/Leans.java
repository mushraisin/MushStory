package dev.mce.runtime.npc;

import dev.mce.data.model.AnimDef.Rest;
import dev.mce.runtime.anim.Touch;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where exactly somebody stands to lean on a block (D164): the movement says what of the body touches it and how far that is
 * from the middle, this finds the wall or the table. Asked by the server and by the editor.
 */
public final class Leans {
    /** How far they go for it by themselves, and how much a turn all round counts against that way. */
    public static final double REACH = 1.8;

    private static final double TURN = 0.6;
    /** Half a body between the feet and what is behind it, and from an edge of a wall that ends there. */
    private static final double BODY = 0.2, EDGE = 0.26;

    private Leans() {}

    /** The nearest place around {@code from}, or none; {@code yaw} is how they would like to stand. */
    public static Optional<Uses.Spot> near(BlockGetter level, Vec3 from, float yaw, Touch rest, double reach) {
        BlockPos middle = BlockPos.containing(from.x, from.y + 0.1, from.z);
        int cells = Mth.ceil(reach);
        Uses.Spot best = null;
        double least = Double.MAX_VALUE;
        for (BlockPos cell : BlockPos.betweenClosed(middle.offset(-cells, -1, -cells), middle.offset(cells, 1, cells))) {
            Double floor = floor(level, cell);
            if (floor == null) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Uses.Spot s = at(level, cell, floor, d, from, rest);
                if (s == null) continue;
                double far = s.pos().distanceTo(from);
                double way = far + Math.abs(Mth.wrapDegrees(s.yaw() - yaw)) / 180 * TURN;
                if (far > reach || way >= least) continue;
                least = way;
                best = s;
            }
        }
        return Optional.ofNullable(best);
    }

    /** At this very block, whichever side of it is nearer to {@code from}. */
    public static Optional<Uses.Spot> to(BlockGetter level, BlockPos block, Vec3 from, Touch rest) {
        Uses.Spot best = null;
        for (Direction d : Direction.Plane.HORIZONTAL)
            for (int down = 0; down <= 1; down++) {
                BlockPos cell = block.relative(d.getOpposite()).below(down);
                Double floor = floor(level, cell);
                Uses.Spot s = floor == null ? null : at(level, cell, floor, d, cell.getBottomCenter(), rest);
                if (s != null && (best == null || s.pos().distanceTo(from) < best.pos().distanceTo(from))) best = s;
            }
        return Optional.ofNullable(best);
    }

    /** The height of what one stands on there, or null when there is nothing or no room. */
    private static Double floor(BlockGetter level, BlockPos cell) {
        VoxelShape in = shape(level, cell);
        if (!in.isEmpty() && in.max(Direction.Axis.Y) > 0.6 || !shape(level, cell.above()).isEmpty()) return null;
        if (!in.isEmpty()) return cell.getY() + in.max(Direction.Axis.Y);
        VoxelShape under = shape(level, cell.below());
        return under.isEmpty() ? null : cell.getY() - 1 + under.max(Direction.Axis.Y);
    }

    private static VoxelShape shape(BlockGetter level, BlockPos b) {
        return level.getBlockState(b).getCollisionShape(level, b);
    }

    private static Uses.Spot at(BlockGetter level, BlockPos cell, double floor, Direction d, Vec3 from, Touch rest) {
        BlockPos wall = cell.relative(d);
        Double face = face(level, wall, d, floor, rest);
        if (face == null) return null;
        Direction.Axis along = d.getClockWise().getAxis();
        // beside it is more of the same, or they keep the shoulders on what there is
        Direction more = Direction.fromAxisAndDirection(along, Direction.AxisDirection.POSITIVE);
        double low = cell.get(along) + (same(level, wall.relative(more.getOpposite()), d, floor, rest, face) ? 0 : EDGE);
        double high = cell.get(along) + 1 - (same(level, wall.relative(more), d, floor, rest, face) ? 0 : EDGE);
        double side = Mth.clamp(from.get(along), low, high);
        double away = face - d.getAxisDirection().getStep() * rest.gap() / 16;
        Vec3 pos = d.getAxis() == Direction.Axis.X ? new Vec3(away, floor, side) : new Vec3(side, floor, away);
        AABB body = new AABB(pos.x - BODY, floor + 0.05, pos.z - BODY, pos.x + BODY, floor + 1.7, pos.z + BODY);
        for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(body.getMinPosition()), BlockPos.containing(body.getMaxPosition())))
            if (shape(level, b).toAabbs().stream().anyMatch(x -> x.move(b).intersects(body))) return null;
        return new Uses.Spot(pos, Mth.wrapDegrees(d.toYRot() + rest.side().turn));
    }

    private static boolean same(BlockGetter level, BlockPos wall, Direction d, double floor, Touch rest, double face) {
        Double other = face(level, wall, d, floor, rest);
        return other != null && Math.abs(other - face) < 0.01;
    }

    /** Where its side towards them is, on the axis of {@code d}; null when it is not what the movement needs. */
    private static Double face(BlockGetter level, BlockPos wall, Direction d, double floor, Touch rest) {
        double high = floor + rest.high() / 16;
        BlockPos at = new BlockPos(wall.getX(), Mth.floor(high - 0.05), wall.getZ());
        VoxelShape s = shape(level, at);
        if (s.isEmpty()) return null;
        Direction.Axis along = d.getClockWise().getAxis();
        if (s.max(along) - s.min(along) < 0.45) return null;
        double top = at.getY() + s.max(Direction.Axis.Y);
        if (rest.side() == Rest.Side.TABLE) {
            if (Math.abs(top - high) > 0.27 || !shape(level, at.above()).isEmpty()) return null;
        } else {
            if (top < high - 0.13) return null;
            // from the hips to the shoulders it is one wall
            if (rest.high() > 16 && shape(level, at.below()).isEmpty()) return null;
        }
        return d.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? at.get(d.getAxis()) + s.min(d.getAxis())
                : at.get(d.getAxis()) + s.max(d.getAxis());
    }
}
