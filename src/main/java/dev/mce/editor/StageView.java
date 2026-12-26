package dev.mce.editor;

import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.List;

/** From where a talk is looked at (D185): from aside, so that all of them are seen and nothing is before them. */
final class StageView {
    private static final double PITCH = 12;
    /** Sides and distances in the order they are tried. */
    private static final int[] SIDES = {90, -90, 60, -60, 120, -120, 30, -30, 150, -150};

    private static final double[] PARTS = {1, 0.75, 0.55};

    private StageView() {}

    /** {@code about}: whom it is about; the others are seen when they are nearer to them than {@code near}. */
    static ShotKeys.View of(AnchorFrame frame, List<V3> all, V3 about, double near) {
        List<V3> seen =
                all.stream().filter(p -> FilmBody.flat(p, about) < near).toList();
        double x = 0, y = 0, z = 0, wide = 0;
        for (V3 p : seen) {
            x += p.x() / seen.size();
            y += p.y() / seen.size();
            z += p.z() / seen.size();
        }
        V3 middle = new V3(x, y + 1.15, z), other = null; // the farthest one: seen across the line to them
        for (V3 p : seen) {
            double far = FilmBody.flat(p, middle);
            if (far >= wide) other = p;
            wide = Math.max(wide, far);
        }
        double across = other == null || wide < 0.2 ? 0 : FilmBody.yaw(middle, other);
        double far = Math.clamp(2.4 + wide * 1.5, 3, 13);
        ShotKeys.View best = null;
        int least = Integer.MAX_VALUE;
        for (double part : PARTS)
            for (int side : SIDES) {
                ShotKeys.View v = view(middle, across + side, far * part);
                int walls = 0;
                for (V3 p : seen)
                    if (RoundWay.blocked(frame, v.pos(), new V3(p.x(), p.y() + 1.5, p.z()))) walls += 3;
                    else if (seen.stream().anyMatch(o -> o != p && before(v.pos(), o, p))) walls++;
                if (walls >= least) continue;
                least = walls;
                best = v;
            }
        return best;
    }

    /** {@code o} stands before {@code p}. */
    private static boolean before(V3 eye, V3 o, V3 p) {
        double far = FilmBody.flat(eye, p), near = FilmBody.flat(eye, o);
        if (near >= far) return false;
        double off = Math.toRadians(FilmBody.yaw(eye, o) - FilmBody.yaw(eye, p));
        return Math.cos(off) > 0 && Math.abs(Math.sin(off)) * near < 0.6;
    }

    private static ShotKeys.View view(V3 middle, double side, double far) {
        double a = Math.toRadians(side), p = Math.toRadians(PITCH), flat = Math.cos(p) * far;
        V3 at = new V3(
                middle.x() + Math.cos(a) * flat, middle.y() + Math.sin(p) * far, middle.z() + Math.sin(a) * flat);
        return new ShotKeys.View(at, PITCH, side + 180, 0, 60);
    }
}
