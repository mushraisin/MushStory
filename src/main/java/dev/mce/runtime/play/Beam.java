package dev.mce.runtime.play;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** The way of a beam between mirrors (D86); the same on both sides. */
public final class Beam {
    /** One step of a mirror. A beam turns by twice as much. */
    public static final double STEP = 22.5;
    /** After so many it is the same again: both sides of a mirror are alike. */
    public static final int STEPS = 8;

    private static final double NEAR = 0.55, FAR = 48;

    /** What stops the beam: where it ends on the way from one point to another. */
    public interface Walls {
        Vec3 end(Vec3 from, Vec3 to);
    }

    /** @param lit the numbers of the crystals it goes through */
    public record Way(List<Vec3> points, Set<Integer> lit) {}

    private Beam() {}

    /** What light does not go through. */
    public static Walls walls(Level level) {
        return (a, b) -> level.clip(new ClipContext(
                        a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()))
                .getLocation();
    }

    public static Way of(Vec3 from, double yaw, List<Vec3> mirrors, List<Double> turns, List<Vec3> crystals, Walls w) {
        List<Vec3> points = new ArrayList<>(List.of(from));
        Set<Integer> lit = new HashSet<>();
        Vec3 at = from;
        int last = -1;
        for (int bounce = 0; bounce <= 2 * mirrors.size(); bounce++) {
            Vec3 d = way(yaw);
            int next = -1;
            double near = FAR;
            for (int i = 0; i < mirrors.size(); i++) {
                double on = i == last ? -1 : along(at, d, mirrors.get(i));
                if (on > 0 && on < near) {
                    near = on;
                    next = i;
                }
            }
            // a mirror may stand higher or lower: the beam goes to its middle
            Vec3 to = next < 0 ? at.add(d.scale(FAR)) : mirrors.get(next), end = w.end(at, to);
            double most = flat(end.subtract(at)) + 0.6;
            for (int i = 0; i < crystals.size(); i++) {
                double on = along(at, d, crystals.get(i));
                if (on > 0 && on < Math.min(near, most)) lit.add(i);
            }
            points.add(end);
            if (next < 0 || end.distanceTo(to) > 0.7 || turns.get(next).isNaN()) break;
            double normal = turns.get(next), against = Math.abs(wrap(yaw + 180 - normal));
            if (Math.abs(against - 90) < 5) break; // it meets the edge of the mirror
            yaw = wrap(2 * normal - yaw + 180);
            at = to;
            last = next;
        }
        return new Way(points, lit);
    }

    /**
     * How the mirrors have to be turned, by steps from where they are, so that every crystal shines; empty when they cannot.
     * Mirrors the light does not need stay as they are.
     */
    public static Optional<List<Double>> solve(Vec3 from, double yaw, List<Vec3> mirrors, List<Double> turns, List<Vec3> crystals, Walls w) {
        List<Double> open = new ArrayList<>(Collections.nCopies(mirrors.size(), Double.NaN));
        if (!turned(from, yaw, mirrors, turns, crystals, w, open)) return Optional.empty();
        for (int i = 0; i < open.size(); i++) if (open.get(i).isNaN()) open.set(i, turns.get(i));
        return Optional.of(open);
    }

    private static boolean turned(Vec3 from, double yaw, List<Vec3> mirrors, List<Double> turns, List<Vec3> crystals, Walls w, List<Double> open) {
        Way way = of(from, yaw, mirrors, open, crystals, w);
        if (way.lit.size() == crystals.size()) return true;
        Vec3 end = way.points.get(way.points.size() - 1);
        int next = -1;
        for (int i = 0; i < mirrors.size(); i++) if (open.get(i).isNaN() && mirrors.get(i).distanceTo(end) < 0.7) next = i;
        if (next < 0) return false;
        for (int k = 0; k < STEPS; k++) {
            open.set(next, turns.get(next) + k * STEP);
            if (turned(from, yaw, mirrors, turns, crystals, w, open)) return true;
        }
        open.set(next, Double.NaN);
        return false;
    }

    /** How a mirror stands that sends light from one place to another. */
    public static double between(Vec3 from, Vec3 mirror, Vec3 to) {
        return wrap((yaw(from, mirror) + yaw(mirror, to) - 180) / 2);
    }

    public static double yaw(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        return Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    /** How far along the beam a point is, or -1 when the beam goes past it. */
    private static double along(Vec3 at, Vec3 d, Vec3 p) {
        Vec3 to = p.subtract(at);
        double on = to.x * d.x + to.z * d.z, side = Math.abs(to.x * d.z - to.z * d.x);
        return on > 0.3 && side < NEAR && Math.abs(to.y) <= on * 0.6 + 0.5 ? on : -1;
    }

    private static double flat(Vec3 v) {
        return Math.sqrt(v.x * v.x + v.z * v.z);
    }

    private static Vec3 way(double yaw) {
        return new Vec3(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw)));
    }

    private static double wrap(double a) {
        a = (a % 360 + 360) % 360;
        return a > 180 ? a - 360 : a;
    }
}
