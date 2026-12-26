package dev.mce.runtime.timeline;

import dev.mce.data.model.CameraShot;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Target;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The camera of a scene at any time: cuts, eased and smooth moves, hand-held sway, views through eyes. */
final class CameraPath {
    private static final V3 ZERO = new V3(0, 0, 0);

    private final List<TrackKey.Camera> keys;
    private final Map<String, List<Double>> curves;
    private final Enums.Perspective usual;

    CameraPath(List<TrackKey.Camera> keys, Map<String, List<Double>> curves, Enums.Perspective usual) {
        this.keys = List.copyOf(keys);
        this.curves = curves;
        this.usual = usual;
    }

    boolean empty() {
        return keys.isEmpty();
    }

    private int segment(double time) {
        int i = 0;
        while (i + 1 < keys.size() && keys.get(i + 1).t() <= time) i++;
        return i;
    }

    /** Whose eyes a shot looks through: first person, aimed at somebody, no place of its own. */
    private Optional<String> through(CameraShot s) {
        if (s.perspective().orElse(usual) != Enums.Perspective.FIRST || s.pos().isPresent()) return Optional.empty();
        return s.target().flatMap(t -> switch (t) {
            case Target.Player p -> Optional.of(SceneTimeline.PLAYER);
            case Target.Actor a -> Optional.of(a.name());
            default -> Optional.empty();
        });
    }

    Optional<String> throughEyes(double time) {
        return empty() ? Optional.empty() : through(keys.get(segment(time)).shot());
    }

    Optional<Target> target(double time) {
        if (empty() || throughEyes(time).isPresent()) return Optional.empty();
        return keys.get(segment(time)).shot().target();
    }

    Optional<Pose> at(double time, TargetResolver targets, SceneTimeline.Eyes eyes) {
        if (empty()) return Optional.empty();
        int i = segment(time);
        TrackKey.Camera a = keys.get(i);
        Pose pa = pose(a, time, targets, eyes);
        if (i + 1 >= keys.size()) return Optional.of(sway(pa, a.shot().sway(), time));
        TrackKey.Camera b = keys.get(i + 1);
        double start = a.t() + a.shot().hold();
        if (b.shot().cut() || time <= start || b.t() <= start)
            return Optional.of(sway(pa, a.shot().sway(), time));
        double raw = (time - start) / (b.t() - start);
        Pose pb = pose(b, time, targets, eyes);
        double sway = Eases.lerp(a.shot().sway(), b.shot().sway(), raw);
        if (a.shot().smooth()) {
            boolean before = i > 0 && !a.shot().cut() && a.shot().hold() == 0;
            boolean after = i + 2 < keys.size()
                    && b.shot().smooth()
                    && b.shot().hold() == 0
                    && !keys.get(i + 2).shot().cut();
            Pose p0 = before ? pose(keys.get(i - 1), time, targets, eyes) : null;
            Pose p3 = after ? pose(keys.get(i + 2), time, targets, eyes) : null;
            double t0 = before ? keys.get(i - 1).t() : 0,
                    t3 = after ? keys.get(i + 2).t() : 0;
            return Optional.of(sway(curve(p0, t0, pa, start, pb, b.t(), p3, t3, raw), sway, time));
        }
        double u = Eases.apply(a.shot().ease(), curves, raw);
        return Optional.of(sway(
                new Pose(
                        new V3(
                                Eases.lerp(pa.pos().x(), pb.pos().x(), u),
                                Eases.lerp(pa.pos().y(), pb.pos().y(), u),
                                Eases.lerp(pa.pos().z(), pb.pos().z(), u)),
                        Eases.lerpAngle(pa.pitch(), pb.pitch(), u),
                        Eases.lerpAngle(pa.yaw(), pb.yaw(), u),
                        Eases.lerpAngle(pa.roll(), pb.roll(), u),
                        Eases.lerp(pa.fov(), pb.fov(), u),
                        u < 0.5 ? pa.perspective() : pb.perspective()),
                sway,
                time));
    }

    /** Passes through the keys without stopping at each; starts and ends gently. */
    private static Pose curve(Pose p0, double t0, Pose a, double ta, Pose b, double tb, Pose p3, double t3, double u) {
        double[] from = numbers(a, a), to = numbers(b, a);
        double[] before = p0 == null ? null : numbers(p0, a), after = p3 == null ? null : numbers(p3, b);
        double[] r = new double[from.length];
        for (int i = 0; i < r.length; i++) {
            double turn = i >= 3 && i < 6 ? to[i] - numbers(b, b)[i] : 0; // both ends count angles the same way
            double in = before == null ? 0 : (to[i] - before[i]) / (tb - t0);
            double out = after == null ? 0 : (after[i] + turn - from[i]) / (t3 - ta);
            r[i] = Eases.hermite(from[i], in, to[i], out, tb - ta, u);
        }
        return new Pose(
                new V3(r[0], r[1], r[2]),
                (float) r[3],
                (float) r[4],
                (float) r[5],
                r[6],
                u < 0.5 ? a.perspective() : b.perspective());
    }

    private static double[] numbers(Pose p, Pose near) {
        return new double[] {
            p.pos().x(),
            p.pos().y(),
            p.pos().z(),
            Eases.lerpAngle(near.pitch(), p.pitch(), 1),
            Eases.lerpAngle(near.yaw(), p.yaw(), 1),
            Eases.lerpAngle(near.roll(), p.roll(), 1),
            p.fov()
        };
    }

    /** A camera somebody holds is never quite still. */
    private static Pose sway(Pose p, double power, double time) {
        if (power <= 0) return p;
        double x = time * 0.045;
        V3 at = p.pos();
        return new Pose(
                new V3(
                        at.x() + 0.03 * power * SceneTimeline.noise(3, x),
                        at.y() + 0.03 * power * SceneTimeline.noise(5, x),
                        at.z() + 0.03 * power * SceneTimeline.noise(8, x)),
                (float) (p.pitch() + 1.6 * power * SceneTimeline.noise(11, x)),
                (float) (p.yaw() + 2.0 * power * SceneTimeline.noise(17, x)),
                (float) (p.roll() + 0.8 * power * SceneTimeline.noise(23, x)),
                p.fov(),
                p.perspective());
    }

    private Pose pose(TrackKey.Camera k, double time, TargetResolver targets, SceneTimeline.Eyes eyes) {
        CameraShot s = k.shot();
        Optional<String> who = through(s);
        if (eyes != null && who.isPresent()) {
            Pose e = eyes.of(who.get(), time);
            return new Pose(e.pos(), e.pitch(), e.yaw(), e.roll(), s.fov(), Enums.Perspective.FIRST);
        }
        Optional<V3> target = s.target().flatMap(t -> targets.resolve(t, time));
        V3 pos = s.pos()
                .filter(p -> !(s.follow() && target.isPresent()))
                .orElseGet(() -> target.map(t -> new V3(
                                t.x() + s.offset().x(),
                                t.y() + s.offset().y(),
                                t.z() + s.offset().z()))
                        .orElse(ZERO));
        float pitch = 0, yaw = 0, roll = 0;
        if (s.rot().isPresent()) {
            pitch = (float) s.rot().get().x();
            yaw = (float) s.rot().get().y();
            roll = (float) s.rot().get().z();
        } else if (target.isPresent()) {
            float[] look = SceneTimeline.lookAt(pos, target.get());
            pitch = look[0];
            yaw = look[1];
        }
        return new Pose(pos, pitch, yaw, roll, s.fov(), s.perspective().orElse(usual));
    }
}
