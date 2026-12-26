package dev.mce.runtime.story;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A line through the points of a way, measured along it. */
public record Way(List<Vec3> points, double[] at) {
    /** Where somebody is beside a way: how far along it, and how far from it. */
    public record Beside(double along, double off) {}

    public static Way of(List<Vec3> points) {
        double[] at = new double[points.size()];
        for (int i = 1; i < at.length; i++) at[i] = at[i - 1] + points.get(i).distanceTo(points.get(i - 1));
        return new Way(List.copyOf(points), at);
    }

    /** A round line through the points instead of corners; two of them stay a straight one. */
    public static List<Vec3> smooth(List<Vec3> p) {
        if (p.size() < 3) return p;
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i < p.size() - 1; i++) {
            Vec3 a = p.get(Math.max(0, i - 1)),
                    b = p.get(i),
                    c = p.get(i + 1),
                    d = p.get(Math.min(p.size() - 1, i + 2));
            int n = (int) Mth.clamp(b.distanceTo(c) / 1.5, 2, 24);
            for (int k = 0; k < n; k++) {
                double t = k / (double) n, tt = t * t, ttt = tt * t;
                out.add(b.scale(2)
                        .add(c.subtract(a).scale(t))
                        .add(a.scale(2)
                                .subtract(b.scale(5))
                                .add(c.scale(4))
                                .subtract(d)
                                .scale(tt))
                        .add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(ttt))
                        .scale(0.5));
            }
        }
        out.add(p.get(p.size() - 1));
        return out;
    }

    public double length() {
        return at[at.length - 1];
    }

    private int part(double s) {
        int i = 1;
        while (i < at.length - 1 && at[i] < s) i++;
        return i;
    }

    public Vec3 point(double s) {
        int i = part(s);
        double d = at[i] - at[i - 1];
        return points.get(i - 1).lerp(points.get(i), d == 0 ? 0 : Mth.clamp((s - at[i - 1]) / d, 0, 1));
    }

    /** Where it goes there, level with the ground. */
    public Vec3 ahead(double s) {
        int i = part(s);
        Vec3 d = points.get(i).subtract(points.get(i - 1)).multiply(1, 0, 1);
        return d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
    }

    /** The nearest place of the way, not looking back further than {@code from}: a way may cross itself. */
    public Beside beside(Vec3 p, double from, double to) {
        Beside best = new Beside(from, Double.MAX_VALUE);
        for (int i = 1; i < at.length; i++) {
            if (at[i] < from || at[i - 1] > to) continue;
            Vec3 a = points.get(i - 1), d = points.get(i).subtract(a);
            double t = d.lengthSqr() == 0 ? 0 : Mth.clamp(p.subtract(a).dot(d) / d.lengthSqr(), 0, 1);
            double off = a.add(d.scale(t)).distanceTo(p);
            if (off < best.off) best = new Beside(at[i - 1] + (at[i] - at[i - 1]) * t, off);
        }
        return best;
    }
}
