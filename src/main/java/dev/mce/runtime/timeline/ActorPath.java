package dev.mce.runtime.timeline;

import dev.mce.data.model.Enums;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * The way of one character through a scene (D25): where it is, where it faces and how far it has
 * walked, all from the keys and the time. Without a {@code rot} it faces where it goes.
 */
final class ActorPath {
    private static final double MOVES = 0.05;
    private static final int TURN = 7;

    /** How a body walks: distance so far, blocks per tick (below zero backwards), and its own walk. */
    record Walk(double distance, double speed, Optional<ResourceLocation> gait) {}

    final List<TrackKey.Actor> keys;
    private final Map<String, List<Double>> curves;
    private final double[] until; // distance walked by each key

    ActorPath(List<TrackKey.Actor> keys, Map<String, List<Double>> curves) {
        this.keys = List.copyOf(keys);
        this.curves = curves;
        until = new double[keys.size()];
        for (int i = 1; i < until.length; i++) {
            until[i] = until[i - 1]
                    + length(i - 1, this.keys.get(i - 1).t(), this.keys.get(i).t());
        }
    }

    private int at(double time) {
        int i = 0;
        while (i + 1 < keys.size() && keys.get(i + 1).t() <= time) i++;
        return i;
    }

    /** The character this one moves along with from the key at {@code time} on. */
    Optional<String> with(double time) {
        return keys.get(at(time)).with();
    }

    V3 pos(double time) {
        return pos(at(time), time);
    }

    private V3 pos(int i, double time) {
        TrackKey.Actor a = keys.get(i);
        if (i + 1 >= keys.size() || time <= a.t()) return a.pos();
        TrackKey.Actor b = keys.get(i + 1);
        double h = b.t() - a.t();
        if (h <= 0) return b.pos();
        double u = (time - a.t()) / h;
        if (a.smooth()) {
            V3 before = i > 0 && keys.get(i - 1).smooth() && !jumps(i)
                    ? keys.get(i - 1).pos()
                    : null;
            double tBefore = before == null ? 0 : keys.get(i - 1).t();
            boolean goesOn = b.smooth() && i + 2 < keys.size() && !jumps(i + 1);
            V3 after = goesOn ? keys.get(i + 2).pos() : null;
            double tAfter = goesOn ? keys.get(i + 2).t() : 0;
            return new V3(
                    spline(
                            before == null ? null : before.x(),
                            tBefore,
                            a.pos().x(),
                            a.t(),
                            b.pos().x(),
                            b.t(),
                            after == null ? null : after.x(),
                            tAfter,
                            u),
                    spline(
                            before == null ? null : before.y(),
                            tBefore,
                            a.pos().y(),
                            a.t(),
                            b.pos().y(),
                            b.t(),
                            after == null ? null : after.y(),
                            tAfter,
                            u),
                    spline(
                            before == null ? null : before.z(),
                            tBefore,
                            a.pos().z(),
                            a.t(),
                            b.pos().z(),
                            b.t(),
                            after == null ? null : after.z(),
                            tAfter,
                            u));
        }
        double e = Eases.apply(a.ease(), curves, u);
        return new V3(
                Eases.lerp(a.pos().x(), b.pos().x(), e),
                Eases.lerp(a.pos().y(), b.pos().y(), e),
                Eases.lerp(a.pos().z(), b.pos().z(), e));
    }

    /** Places of two keys cannot be joined when they are counted from different characters. */
    private boolean jumps(int i) {
        return !keys.get(i).with().equals(keys.get(i - 1).with());
    }

    private static double spline(
            Double p0, double t0, double p1, double t1, double p2, double t2, Double p3, double t3, double u) {
        double in = p0 == null ? 0 : (p2 - p0) / (t2 - t0), out = p3 == null ? 0 : (p3 - p1) / (t3 - t1);
        return Eases.hermite(p1, in, p2, out, t2 - t1, u);
    }

    // --- walking ---

    private double length(int i, double from, double to) {
        double d = 0;
        V3 last = pos(i, from);
        for (int s = 1; s <= 16; s++) {
            V3 p = pos(i, from + (to - from) * s / 16);
            d += flat(last, p);
            last = p;
        }
        return d;
    }

    private static double flat(V3 a, V3 b) {
        return Math.hypot(b.x() - a.x(), b.z() - a.z());
    }

    Walk walk(double time) {
        int i = at(time);
        TrackKey.Actor a = keys.get(i);
        Optional<ResourceLocation> gait = Optional.empty();
        for (int k = i; k >= 0 && gait.isEmpty(); k--) gait = keys.get(k).gait();
        if (i + 1 >= keys.size() || time < a.t() || jumps(i + 1)) return new Walk(until[i], 0, gait);
        double t0 = Math.max(a.t(), time - 0.5), t1 = Math.min(keys.get(i + 1).t(), time + 0.5);
        if (t1 <= t0) return new Walk(until[i], 0, gait);
        V3 from = pos(i, t0), to = pos(i, t1);
        double speed = flat(from, to) / (t1 - t0);
        if (speed > 1e-3) {
            double face = Math.toRadians(yaw(time));
            double ahead = (to.x() - from.x()) * Math.cos(face) + (to.z() - from.z()) * Math.sin(face);
            if (ahead < -0.3 * speed) speed = -speed;
        }
        return new Walk(until[i] + length(i, a.t(), time), speed, gait);
    }

    // --- facing ---

    private boolean moves(int i) {
        return i >= 0
                && i + 1 < keys.size()
                && !jumps(i + 1)
                && flat(keys.get(i).pos(), keys.get(i + 1).pos()) > MOVES;
    }

    private Optional<Double> along(int i, double time) {
        double from = keys.get(i).t(), to = keys.get(i + 1).t();
        V3 a = pos(i, Math.max(from, time - 1)), b = pos(i, Math.min(to, time + 1));
        if (flat(a, b) < 1e-4) {
            a = keys.get(i).pos();
            b = keys.get(i + 1).pos();
        }
        return flat(a, b) < 1e-4
                ? Optional.empty()
                : Optional.of(Math.toDegrees(Math.atan2(b.z() - a.z(), b.x() - a.x())));
    }

    /** Where it faces while standing at a key. */
    private double standing(int i) {
        TrackKey.Actor k = keys.get(i);
        if (k.rot().isPresent()) return k.rot().get().y();
        if (moves(i - 1)) return along(i - 1, k.t()).orElse(0.0);
        if (i > 0) return standing(i - 1);
        return moves(0) ? along(0, k.t()).orElse(0.0) : 0;
    }

    float yaw(double time) {
        int i = at(time);
        TrackKey.Actor a = keys.get(i);
        if (i + 1 >= keys.size() || time <= a.t()) return (float) standing(i);
        TrackKey.Actor b = keys.get(i + 1);
        double h = b.t() - a.t(), e = time - a.t();
        boolean told = a.rot().isPresent() && b.rot().isPresent();
        if (told || !moves(i)) {
            double u = Eases.apply(a.ease(), curves, e / h);
            return Eases.lerpAngle((float) standing(i), (float) standing(i + 1), u);
        }
        double turn = Math.min(TURN, h / 3);
        float way = along(i, time).orElse(standing(i)).floatValue();
        if (e < turn) way = Eases.lerpAngle((float) standing(i), way, smooth(e / turn));
        if (b.rot().isPresent() && h - e < turn) {
            way = Eases.lerpAngle((float) standing(i + 1), way, smooth((h - e) / turn));
        }
        return way;
    }

    private float pitch(double time) {
        int i = at(time);
        float a = keys.get(i).rot().map(r -> (float) r.x()).orElse(0f);
        if (i + 1 >= keys.size()) return a;
        TrackKey.Actor b = keys.get(i + 1);
        double u = (time - keys.get(i).t()) / Math.max(1, b.t() - keys.get(i).t());
        return Eases.lerpAngle(a, b.rot().map(r -> (float) r.x()).orElse(0f), Math.max(0, Math.min(1, u)));
    }

    private static double smooth(double x) {
        return x * x * (3 - 2 * x);
    }

    Pose pose(double time) {
        return new Pose(pos(time), pitch(time), yaw(time), 0, 0, Enums.Perspective.THIRD);
    }
}
