package dev.mce.runtime.play;

import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Where a place is and where its edge is; both sides count with it (D181). */
public record ZoneArea(TriggerDef.Shape shape, AnchorFrame frame) {
    /** So far from the edge the middle of a body stays. */
    private static final double BODY = 0.31;

    public boolean has(Vec3 at) {
        V3 l = local(at);
        return switch (shape) {
            case TriggerDef.Box b ->
                between(l.x(), b.min().x(), b.max().x(), 0)
                        && between(l.y(), b.min().y(), b.max().y(), 0)
                        && between(l.z(), b.min().z(), b.max().z(), 0);
            case TriggerDef.Sphere s -> far(l, s, true) <= s.radius();
        };
    }

    /** The box around it. */
    AABB around() {
        V3 a = shape instanceof TriggerDef.Box b ? b.min() : less(((TriggerDef.Sphere) shape), -1);
        V3 z = shape instanceof TriggerDef.Box b ? b.max() : less(((TriggerDef.Sphere) shape), 1);
        AABB out = null;
        for (double x : new double[] {a.x(), z.x()})
            for (double side : new double[] {a.z(), z.z()}) {
                V3 low = frame.toWorld(new V3(x, a.y(), side));
                AABB corner = new AABB(low.x(), low.y(), low.z(), low.x(), low.y() + z.y() - a.y(), low.z());
                out = out == null ? corner : out.minmax(corner);
            }
        return out;
    }

    private static V3 less(TriggerDef.Sphere s, int way) {
        double r = s.radius() * way;
        return new V3(s.center().x() + r, s.center().y() + r, s.center().z() + r);
    }

    /** The nearest point where whoever may not go out still is; how high they are does not matter. */
    public Vec3 inside(Vec3 at) {
        V3 l = local(at);
        return switch (shape) {
            case TriggerDef.Box b ->
                world(clamp(l.x(), b.min().x(), b.max().x()), l.y(), clamp(l.z(), b.min().z(), b.max().z()), at);
            case TriggerDef.Sphere s -> {
                double far = far(l, s, false), most = Math.max(0.1, s.radius() - BODY);
                yield far <= most ? at : ring(l, s, most / far, at);
            }
        };
    }

    /** The nearest point where whoever may not go in is outside. */
    public Vec3 outside(Vec3 at) {
        if (!has(at)) return at;
        V3 l = local(at);
        return switch (shape) {
            case TriggerDef.Box b -> {
                double x0 = Math.min(b.min().x(), b.max().x()) - BODY, x1 = Math.max(b.min().x(), b.max().x()) + BODY;
                double z0 = Math.min(b.min().z(), b.max().z()) - BODY, z1 = Math.max(b.min().z(), b.max().z()) + BODY;
                double left = l.x() - x0, right = x1 - l.x(), near = l.z() - z0, away = z1 - l.z();
                double least = Math.min(Math.min(left, right), Math.min(near, away));
                if (least == left) yield world(x0, l.y(), l.z(), at);
                if (least == right) yield world(x1, l.y(), l.z(), at);
                yield world(l.x(), l.y(), least == near ? z0 : z1, at);
            }
            case TriggerDef.Sphere s -> {
                double far = far(l, s, false);
                yield far < 0.01
                        ? world(s.center().x() + s.radius() + BODY, l.y(), l.z(), at)
                        : ring(l, s, (s.radius() + BODY) / far, at);
            }
        };
    }

    private V3 local(Vec3 at) {
        return frame.toLocal(new V3(at.x, at.y, at.z));
    }

    /** The height is that of the one who is moved. */
    private Vec3 world(double x, double y, double z, Vec3 at) {
        V3 w = frame.toWorld(new V3(x, y, z));
        return new Vec3(w.x(), at.y, w.z());
    }

    private Vec3 ring(V3 l, TriggerDef.Sphere s, double part, Vec3 at) {
        double x = s.center().x() + (l.x() - s.center().x()) * part, z = s.center().z() + (l.z() - s.center().z()) * part;
        return world(x, l.y(), z, at);
    }

    private static double far(V3 l, TriggerDef.Sphere s, boolean high) {
        double dx = l.x() - s.center().x(), dz = l.z() - s.center().z(), dy = high ? l.y() - s.center().y() : 0;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double clamp(double v, double a, double b) {
        double low = Math.min(a, b) + BODY, high = Math.max(a, b) - BODY;
        return low > high ? (a + b) / 2 : Math.clamp(v, low, high);
    }

    private static boolean between(double v, double a, double b, double more) {
        return v >= Math.min(a, b) - more && v <= Math.max(a, b) + more;
    }
}
