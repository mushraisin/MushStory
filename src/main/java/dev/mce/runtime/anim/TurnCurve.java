package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Easing;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Eases;
import java.util.List;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How a bone turns from key to key (D164): by the shortest way, as a whole. Number by number an arm that goes behind the head
 * swirls around its shoulder, though both poses are right. Pure math; tools/moves/turns.py does the same.
 */
final class TurnCurve {
    private static final float RAD = (float) (Math.PI / 180);

    private TurnCurve() {}

    static V3 at(AnimDef def, Bone bone, double time) {
        List<AnimDef.Key> keys = def.keys();
        int a = -1, b = -1;
        for (int i = 0; i < keys.size() && b < 0; i++) {
            if (keys.get(i).rot().get(bone) == null) continue;
            if (keys.get(i).t() <= time) a = i;
            else b = i;
        }
        if (a < 0) return b < 0 ? null : keys.get(b).rot().get(bone);
        AnimDef.Key from = keys.get(a);
        V3 va = from.rot().get(bone);
        if (b < 0 || time <= from.t()) return va;
        AnimDef.Key to = keys.get(b);
        V3 vb = to.rot().get(bone);
        if (bone.joint() || spins(va, vb)) return Curve.at(def, k -> k.rot().get(bone), time);

        double h = to.t() - from.t(), u = (time - from.t()) / h;
        Quaternionf qa = of(va), qb = of(vb);
        Vector3f way = log(qa, qb), v;
        double e = u;
        if (from.ease().kind() != Easing.Kind.SMOOTH) {
            e = Eases.apply(from.ease(), Map.of(), u);
            v = new Vector3f(way).mul((float) e);
        } else {
            Vector3f out = speed(def, bone, a, qa);
            Vector3f in = carried(way, speed(def, bone, b, qb));
            v = new Vector3f();
            for (int i = 0; i < 3; i++)
                v.setComponent(i, (float) Eases.hermite(0, out.get(i), way.get(i), in.get(i), h, u));
        }
        Vector3f r = new Vector3f();
        BodyPose.angles(qa.mul(exp(v), new Quaternionf()), r);
        // written as near as can be to the numbers of the author
        V3 like = new V3(
                va.x() + (vb.x() - va.x()) * e, va.y() + (vb.y() - va.y()) * e, va.z() + (vb.z() - va.z()) * e);
        return nearest(r, like);
    }

    /** Somebody who turns half round or more around one line is meant to do so, whatever is shorter. */
    static boolean spins(V3 a, V3 b) {
        double x = Math.abs(a.x() - b.x()), y = Math.abs(a.y() - b.y()), z = Math.abs(a.z() - b.z());
        double most = Math.max(x, Math.max(y, z));
        return most >= 170 && x + y + z - most < 40;
    }

    /** How fast it turns at a key, against itself: as {@link Curve} has it, none where the movement turns back. */
    private static Vector3f speed(AnimDef def, Bone bone, int at, Quaternionf me) {
        Curve.Beside s = Curve.beside(def, k -> k.rot().get(bone), at);
        if (s == null) return new Vector3f();
        Vector3f a = log(me, of(s.a())), b = log(me, of(s.b()));
        return new Vector3f(
                (float) Curve.slope(a.x, 0, b.x, s.before(), s.after()),
                (float) Curve.slope(a.y, 0, b.y, s.before(), s.after()),
                (float) Curve.slope(a.z, 0, b.z, s.before(), s.after()));
    }

    /** A speed at the end of {@code way}, seen from its beginning. */
    private static Vector3f carried(Vector3f way, Vector3f speed) {
        float a = way.length();
        if (a < 1e-3f) return speed;
        Vector3f one = way.cross(speed, new Vector3f()), two = way.cross(one, new Vector3f());
        double k = 1 / (a * a) - (1 + Math.cos(a)) / (2 * a * Math.max(1e-4, Math.sin(a)));
        return new Vector3f(speed).fma(0.5f, one).fma((float) k, two);
    }

    private static Quaternionf of(V3 v) {
        return new Quaternionf().rotationZYX((float) v.z() * RAD, (float) v.y() * RAD, (float) v.x() * RAD);
    }

    /** The turn from one to the other as an axis times an angle. */
    private static Vector3f log(Quaternionf from, Quaternionf to) {
        Quaternionf q = new Quaternionf(from).conjugate().mul(to);
        if (q.w < 0) q.set(-q.x, -q.y, -q.z, -q.w);
        float s = (float) Math.sqrt(q.x * q.x + q.y * q.y + q.z * q.z);
        float k = s < 1e-6f ? 2 : 2 * (float) Math.atan2(s, q.w) / s;
        return new Vector3f(q.x, q.y, q.z).mul(k);
    }

    private static Quaternionf exp(Vector3f v) {
        float a = v.length();
        return a < 1e-6f ? new Quaternionf() : new Quaternionf().rotationAxis(a, v.x / a, v.y / a, v.z / a);
    }

    private static V3 nearest(Vector3f r, V3 like) {
        double x = Math.toDegrees(r.x), y = Math.toDegrees(r.y), z = Math.toDegrees(r.z);
        V3 one = near(x, y, z, like), two = near(x + 180, 180 - y, z + 180, like);
        return far(two, like) < far(one, like) - 0.1 ? two : one;
    }

    private static V3 near(double x, double y, double z, V3 to) {
        return new V3(
                x - 360 * Math.round((x - to.x()) / 360),
                y - 360 * Math.round((y - to.y()) / 360),
                z - 360 * Math.round((z - to.z()) / 360));
    }

    private static double far(V3 a, V3 b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()) + Math.abs(a.z() - b.z());
    }
}
