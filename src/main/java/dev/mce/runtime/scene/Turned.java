package dev.mce.runtime.scene;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A turn of blocks by whole quarters, around any side (D279): where the east, the top and the south of each come to. */
record Turned(Direction x, Direction y, Direction z) {
    /**
     * @param turn of a thing in scene space: forward, up, right
     * @param yaw where forward of the scene looks, in quarters from the south
     */
    static Turned of(Quaternionf turn, int yaw) {
        Direction forward = Direction.from2DDataValue(Math.floorMod(yaw, 4)), right = forward.getClockWise();
        Quaternionf all = new Quaternionf();
        return new Turned(
                way(turn, all, forward, right, Direction.EAST), way(turn, all, forward, right, Direction.UP), way(turn, all, forward, right, Direction.SOUTH));
    }

    private static Direction way(Quaternionf turn, Quaternionf spare, Direction forward, Direction right, Direction of) {
        Vec3i n = of.getNormal();
        Vector3f local = spare.set(turn).transform(new Vector3f(dot(n, forward), n.getY(), dot(n, right)));
        Vec3i f = forward.getNormal(), r = right.getNormal();
        return Direction.getNearest(
                local.x * f.getX() + local.z * r.getX(), local.y, local.x * f.getZ() + local.z * r.getZ());
    }

    private static int dot(Vec3i a, Direction b) {
        Vec3i n = b.getNormal();
        return a.getX() * n.getX() + a.getY() * n.getY() + a.getZ() * n.getZ();
    }

    BlockPos cell(BlockPos d) {
        return new BlockPos(
                d.getX() * x.getStepX() + d.getY() * y.getStepX() + d.getZ() * z.getStepX(),
                d.getX() * x.getStepY() + d.getY() * y.getStepY() + d.getZ() * z.getStepY(),
                d.getX() * x.getStepZ() + d.getY() * y.getStepZ() + d.getZ() * z.getStepZ());
    }

    private Direction side(Direction d) {
        BlockPos to = cell(new BlockPos(d.getNormal()));
        return Direction.getNearest(to.getX(), to.getY(), to.getZ());
    }

    BlockState state(BlockState s, ServerLevel level, BlockPos at) {
        if (y == Direction.UP) return s.rotate(level, at, Rotation.values()[Math.floorMod(x.get2DDataValue() - Direction.EAST.get2DDataValue(), 4)]);
        if (s.hasProperty(BlockStateProperties.AXIS)) {
            Direction now = side(Direction.fromAxisAndDirection(s.getValue(BlockStateProperties.AXIS), Direction.AxisDirection.POSITIVE));
            return s.setValue(BlockStateProperties.AXIS, now.getAxis());
        }
        for (Property<?> p : s.getProperties())
            if (p instanceof DirectionProperty d && d.getPossibleValues().size() == 6) s = s.setValue(d, side(s.getValue(d)));
        return s;
    }
}
