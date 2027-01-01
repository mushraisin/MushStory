package dev.mce.runtime.npc;

import dev.mce.data.model.Errand.How;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/** What can be done with a block, and where one is for it (D118). Asked by the server and by the editor. */
public final class Uses {
    /** From the soles to where the legs of one who sits touch the chair. */
    private static final double LAP = 0.44;

    private Uses() {}

    /** Where a body is and which way it looks. */
    public record Spot(Vec3 pos, float yaw) {}

    /** The block that is meant: the place may lie on top of it. */
    public static BlockPos block(Level level, Vec3 pos) {
        BlockPos b = BlockPos.containing(pos);
        if (!level.getBlockState(b).isAir()) return low(level, b);
        BlockPos under = BlockPos.containing(pos.x, pos.y - 0.55, pos.z);
        return usual(level, under) == How.GO ? b : low(level, under);
    }

    /** The lower half of what is two blocks high. */
    private static BlockPos low(Level level, BlockPos b) {
        BlockState s = level.getBlockState(b);
        return s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                        && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                ? b.below()
                : b;
    }

    /** What one does with it when nothing else is said. */
    public static How usual(Level level, BlockPos b) {
        BlockState s = level.getBlockState(b);
        Block k = s.getBlock();
        if (k instanceof BedBlock) return How.LIE;
        if (seat(s)) return How.SIT;
        if (k instanceof CampfireBlock) return s.getValue(CampfireBlock.LIT) ? How.WORK : How.LIGHT;
        if (k instanceof AbstractCandleBlock || k instanceof RedstoneLampBlock)
            return s.getValue(BlockStateProperties.LIT) ? How.OUT : How.LIGHT;
        if (Works.of(s) != Works.USUAL) return How.WORK;
        if (toggles(s)) return How.USE;
        var inside = level.getBlockEntity(b);
        if (inside instanceof Container || inside instanceof EnderChestBlockEntity) return How.OPEN;
        return How.GO;
    }

    /** All that makes sense there, the usual one first. */
    public static List<How> all(Level level, BlockPos b) {
        BlockState s = level.getBlockState(b);
        LinkedHashSet<How> out = new LinkedHashSet<>();
        out.add(usual(level, b));
        double top = top(level, b);
        out.add(How.GO);
        if (top > 0.2) out.add(How.SIT);
        out.add(How.LOOK);
        out.add(How.TAKE);
        if (top > 0) out.add(How.PUT);
        if (top > 0.6) out.add(How.LEAN);
        out.add(How.WORK);
        if (level.getBlockEntity(b) instanceof Container) out.add(How.OPEN);
        if (s.hasProperty(BlockStateProperties.LIT) || s.getLightEmission(level, b) > 0) {
            out.add(How.LIGHT);
            out.add(How.OUT);
        }
        if (toggles(s)) out.add(How.USE);
        if (top > 0.2) out.add(How.LIE);
        return new ArrayList<>(out);
    }

    static boolean toggles(BlockState s) {
        Block k = s.getBlock();
        return k instanceof DoorBlock
                || k instanceof TrapDoorBlock
                || k instanceof FenceGateBlock
                || k instanceof LeverBlock
                || k instanceof ButtonBlock;
    }

    /** Also the chairs of other mods, by their names. */
    private static boolean seat(BlockState s) {
        if (s.getBlock() instanceof StairBlock) return s.getValue(StairBlock.HALF) == Half.BOTTOM;
        if (s.getBlock() instanceof SlabBlock) return s.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return id.matches("(.*_)?(chair|armchair|bench|sofa|couch|stool|seat|throne|pouf)(_.*)?");
    }

    /** How high its middle is, 0 to 1. */
    static double top(Level level, BlockPos b) {
        BlockState s = level.getBlockState(b);
        if (s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == Half.BOTTOM) return 0.5;
        var shape = s.getCollisionShape(level, b);
        if (shape.isEmpty()) return 0;
        double y = shape.max(Direction.Axis.Y, 0.5, 0.5);
        return Mth.clamp(Double.isFinite(y) ? y : shape.max(Direction.Axis.Y), 0, 1);
    }

    /** Where things lie on it. */
    public static Vec3 surface(Level level, BlockPos b) {
        return Vec3.atBottomCenterOf(b).add(0, top(level, b), 0);
    }

    private static Direction faces(BlockState s) {
        if (s.getBlock() instanceof StairBlock)
            return s.getValue(StairBlock.FACING).getOpposite();
        return s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? s.getValue(BlockStateProperties.HORIZONTAL_FACING)
                : null;
    }

    private static boolean free(Level level, BlockPos b) {
        return level.getBlockState(b).getCollisionShape(level, b).isEmpty();
    }

    private static boolean stands(Level level, BlockPos b) {
        return free(level, b) && free(level, b.above()) && !free(level, b.below());
    }

    /** Where one stands to do it: before its front if there is room, else at the nearest side. */
    public static Vec3 before(Level level, BlockPos b, How how, Vec3 from) {
        BlockState s = level.getBlockState(b);
        boolean on = how == How.GO && free(level, b);
        if (on) return Vec3.atBottomCenterOf(stands(level, b) || !stands(level, b.below()) ? b : b.below());
        Direction front = how == How.SIT || how == How.OPEN || how == How.WORK || how == How.USE ? faces(s) : null;
        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock) front = null;
        Vec3 best = null;
        double least = Double.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL)
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos at = b.relative(d).above(dy);
                if (!stands(level, at)) continue;
                Vec3 v = Vec3.atBottomCenterOf(at);
                double far = v.distanceTo(from) + (dy > 0 ? 12 : -dy * 2) - (d == front ? 6 : 0); // not on the table
                if (far >= least) continue;
                least = far;
                best = v;
            }
        return best != null ? best : Vec3.atBottomCenterOf(b).add(0, top(level, b), 0);
    }

    /** One who sits looks to the front of the chair, a stool has none: to the table beside it. */
    public static Spot sits(Level level, BlockPos b, Vec3 from) {
        BlockState s = level.getBlockState(b);
        Direction to = faces(s);
        if (to == null)
            for (Direction d : Direction.Plane.HORIZONTAL)
                if (!free(level, b.relative(d))
                        && !seat(level.getBlockState(b.relative(d)))
                        && free(level, b.relative(d).above())) to = d;
        if (to == null) {
            Vec3 way = from.subtract(b.getCenter());
            to = Direction.getNearest(way.x, 0, way.z);
        }
        double ahead = s.getBlock() instanceof StairBlock ? 0.14 : 0.04, top = top(level, b);
        Vec3 at = Vec3.atBottomCenterOf(b).add(to.getStepX() * ahead, top - (top > 0 ? LAP : 0), to.getStepZ() * ahead);
        return new Spot(at, to.toYRot());
    }

    /** The head on the pillow, in the middle between both halves. */
    public static Spot lies(Level level, BlockPos b, Vec3 from) {
        BlockState s = level.getBlockState(b);
        double top = top(level, b);
        if (s.getBlock() instanceof BedBlock) {
            Direction head = s.getValue(BedBlock.FACING);
            double way = s.getValue(BedBlock.PART) == BedPart.FOOT ? 0.5 : -0.5;
            return new Spot(
                    Vec3.atBottomCenterOf(b).add(head.getStepX() * way, 0.5625, head.getStepZ() * way),
                    head.getOpposite().toYRot());
        }
        Vec3 way = from.subtract(b.getCenter());
        return new Spot(
                Vec3.atBottomCenterOf(b).add(0, top, 0),
                Direction.getNearest(way.x, 0, way.z).toYRot());
    }

    /** The movement of somebody who does it there; {@code low}: they have to bend down for it. */
    public static String shows(Level level, BlockPos b, How how, boolean low) {
        return switch (how) {
            case SIT -> top(level, b) > 0.2 ? "mce:sit_chair" : "mce:sit";
            case LIE -> "mce:lie";
            case WORK -> "mce:" + Works.of(level.getBlockState(b)).anim();
            case LEAN -> "mce:idle_lean";
            case GIVE -> "mce:give";
            case TAKE, PUT -> low ? "mce:pick_up" : "mce:reach";
            case OPEN, USE, LIGHT, OUT -> low && how != How.OPEN ? "mce:reach_low" : "mce:reach";
            default -> "";
        };
    }

    static float yaw(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
    }
}
