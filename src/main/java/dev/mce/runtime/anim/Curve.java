package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Easing;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Eases;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** How one bone goes from key to key (D45). Pure math. */
final class Curve {
    private Curve() {}

    /** The value at a time from the keys where {@code value} is not null, or null when none has one. */
    static V3 at(AnimDef def, Function<AnimDef.Key, V3> value, double time) {
        List<AnimDef.Key> keys = def.keys();
        int a = -1, b = -1;
        for (int i = 0; i < keys.size() && b < 0; i++) {
            if (value.apply(keys.get(i)) == null) continue;
            if (keys.get(i).t() <= time) a = i;
            else b = i;
        }
        if (a < 0) return b < 0 ? null : value.apply(keys.get(b));
        AnimDef.Key from = keys.get(a);
        V3 va = value.apply(from);
        if (b < 0) return va;
        AnimDef.Key to = keys.get(b);
        V3 vb = value.apply(to);
        double h = to.t() - from.t(), u = (time - from.t()) / h;
        if (from.ease().kind() != Easing.Kind.SMOOTH) {
            double e = Eases.apply(from.ease(), Map.of(), u);
            return new V3(
                    va.x() + (vb.x() - va.x()) * e, va.y() + (vb.y() - va.y()) * e, va.z() + (vb.z() - va.z()) * e);
        }
        V3 out = speed(def, value, a), in = speed(def, value, b);
        return new V3(
                Eases.hermite(va.x(), out.x(), vb.x(), in.x(), h, u),
                Eases.hermite(va.y(), out.y(), vb.y(), in.y(), h, u),
                Eases.hermite(va.z(), out.z(), vb.z(), in.z(), h, u));
    }

    /** What a key has on both sides, and how many ticks away. */
    record Beside(V3 a, V3 b, double before, double after) {}

    /** Null where the movement starts or ends. In a loop the end goes on at the start. */
    static Beside beside(AnimDef def, Function<AnimDef.Key, V3> value, int at) {
        AnimDef.Key me = def.keys().get(at), a = beside(def, value, at, -1), b = beside(def, value, at, 1);
        if (a == null || b == null) return null;
        // a neighbour from the other side of a loop is as far as if the animation went on
        double before = me.t() - a.t(), after = b.t() - me.t();
        if (before < 0) before += def.round();
        if (after < 0) after += def.round();
        return before <= 0 || after <= 0 ? null : new Beside(value.apply(a), value.apply(b), before, after);
    }

    /**
     * The speed at a key: along the line between its neighbours, zero where the movement starts, ends or
     * turns back, so it never goes past a pose.
     */
    private static V3 speed(AnimDef def, Function<AnimDef.Key, V3> value, int at) {
        Beside s = beside(def, value, at);
        if (s == null) return V3.ZERO;
        V3 va = s.a, m = value.apply(def.keys().get(at)), vb = s.b;
        return new V3(
                slope(va.x(), m.x(), vb.x(), s.before, s.after),
                slope(va.y(), m.y(), vb.y(), s.before, s.after),
                slope(va.z(), m.z(), vb.z(), s.before, s.after));
    }

    private static AnimDef.Key beside(AnimDef def, Function<AnimDef.Key, V3> value, int at, int way) {
        List<AnimDef.Key> keys = def.keys();
        int i = next(keys, value, at, way), edge = way < 0 ? def.into() : def.length();
        if (i >= 0) return keys.get(i);
        if (!def.loop() || keys.get(at).t() != edge) return null;
        int same = next(keys, value, way < 0 ? keys.size() : -1, way); // this moment at the other end
        while (way > 0 && same >= 0 && keys.get(same).t() < def.into()) same = next(keys, value, same, way);
        if (same < 0 || keys.get(same).t() != (way < 0 ? def.length() : def.into())) return null;
        i = next(keys, value, same, way);
        return i < 0 ? null : keys.get(i);
    }

    static double slope(double a, double m, double b, double before, double after) {
        double one = (m - a) / before, two = (b - m) / after;
        if (one * two <= 0) return 0;
        double most = 3 * Math.min(Math.abs(one), Math.abs(two));
        return Math.clamp((b - a) / (before + after), -most, most);
    }

    private static int next(List<AnimDef.Key> keys, Function<AnimDef.Key, V3> value, int from, int way) {
        for (int i = from + way; i >= 0 && i < keys.size(); i += way) if (value.apply(keys.get(i)) != null) return i;
        return -1;
    }
}
