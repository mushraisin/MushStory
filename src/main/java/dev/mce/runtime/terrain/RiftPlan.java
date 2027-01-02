package dev.mce.runtime.terrain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Which blocks go when the ground opens along a line (D280); the same on the server and in the picture of the editor. */
public final class RiftPlan {
    public static final int MOST = 40000;

    /**
     * @param when 0 to 1, in which order they go
     * @param floor the thing that lies inside comes there
     */
    public record Cell(BlockPos at, float when, boolean floor) {}

    private RiftPlan() {}

    /** @param way points on the ground, in the world */
    public static List<Cell> of(BlockGetter level, List<Vec3> way, double width, int depth, int fill) {
        List<Cell> out = new ArrayList<>();
        if (way.size() < 2) return out;
        double lasts = 0, lowX = Double.MAX_VALUE, lowZ = lowX, highX = -lowX, highZ = -lowX, wide = width * 0.9 + 2;
        for (int i = 0; i < way.size(); i++) {
            Vec3 p = way.get(i);
            if (i > 0) lasts += flat(way.get(i - 1), p);
            lowX = Math.min(lowX, p.x - wide);
            lowZ = Math.min(lowZ, p.z - wide);
            highX = Math.max(highX, p.x + wide);
            highZ = Math.max(highZ, p.z + wide);
        }
        if (lasts < 1 || lasts > 400) return out;
        for (int x = (int) Math.floor(lowX); x <= highX; x++)
            for (int z = (int) Math.floor(lowZ); z <= highZ && out.size() < MOST; z++) column(level, way, lasts, width, depth, fill, x, z, out);
        out.sort(Comparator.comparingDouble(Cell::when));
        return out;
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(b.x - a.x, b.z - a.z);
    }

    private static void column(BlockGetter level, List<Vec3> way, double lasts, double width, int depth, int fill, int x, int z, List<Cell> out) {
        double px = x + 0.5, pz = z + 0.5, best = Double.MAX_VALUE, along = 0, high = 0, side = 0, done = 0;
        for (int i = 1; i < way.size(); i++) {
            Vec3 a = way.get(i - 1), b = way.get(i);
            double dx = b.x - a.x, dz = b.z - a.z, l = Math.hypot(dx, dz);
            if (l < 1e-6) continue;
            double t = Math.clamp(((px - a.x) * dx + (pz - a.z) * dz) / (l * l), 0, 1);
            double ox = px - a.x - dx * t, oz = pz - a.z - dz * t, far = Math.hypot(ox, oz);
            if (far < best) {
                best = far;
                along = done + t * l;
                high = a.y + (b.y - a.y) * t;
                side = far * Math.signum(dx * oz - dz * ox);
            }
            done += l;
        }
        if (best > width * 0.9 + 2) return;
        // thin at both ends, never straight, and never of one width
        double in = Math.sqrt(Math.sin(Math.PI * Math.clamp(along / lasts, 0, 1)));
        double off = side - (Surface.soft(along * 0.3, 1) - 0.5) * Math.min(5, width * 0.7) * in;
        double half = width / 2 * (0.3 + 0.7 * in) * (0.75 + 0.5 * Surface.soft(along * 0.2, off > 0 ? 2 : 3)) + 0.9 * (Surface.chance(x, 5, z) - 0.5);
        double q = Math.abs(off) / Math.max(0.5, half);
        if (q > 1 || best == 0 && in == 0) return;
        double deep = depth * (0.25 + 0.75 * in), down = deep * (1 - 0.7 * Math.pow(q, 6)) - 1.6 * Surface.chance(x, 0, z);
        OptionalInt top = Surface.top(level, x, z, (int) Math.round(high) - 1);
        if (top.isEmpty() || down < 1) return;
        int from = top.getAsInt(), floor = (int) Math.round(high) - 1 - (int) Math.round(deep) + fill;
        double begins = along / lasts * 0.7;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, 0, z);
        for (int y = from + 1; y <= from + 32; y++) { // what grows on it goes with it
            BlockState s = level.getBlockState(at.setY(y));
            if (s.isAir() || !Surface.tree(s) && s.isCollisionShapeFullBlock(level, at)) break;
            add(level, at, s, begins, false, out);
        }
        int low = from - (int) Math.round(down);
        for (int y = from; y > low; y--)
            add(level, at.setY(y), level.getBlockState(at), begins + 0.3 * (from - y) / depth, y <= floor, out);
    }

    private static void add(BlockGetter level, BlockPos at, BlockState s, double when, boolean floor, List<Cell> out) {
        if (s.getDestroySpeed(level, at) < 0 && !(s.getBlock() instanceof LiquidBlock)) return; // the floor of the world
        if (s.isAir() && !floor) return;
        out.add(new Cell(at.immutable(), (float) Math.min(1, when + 0.05 * Surface.chance(at.getX(), at.getY(), at.getZ())), floor));
    }
}
