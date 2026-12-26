package dev.mce.editor;

import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The coloured rings and arrows at a bone (D45): rings turn it, arrows move it, x is red, y green and
 * z blue. Always as big on the screen, no matter how far the body is.
 *
 * @param axes one long, in model space; an axis that is null has no handle
 */
record Gizmo(Sight sight, Vector3f at, Vector3f[] axes, boolean turns) {
    /** The handle that is not on an axis: around the view, or freely across it. */
    static final int FREE = 3, NONE = -1;

    static final int[] COLORS = {0xFFF2606A, 0xFF7BD86A, 0xFF5C9DF5, 0xFFE8ECF6};
    private static final float RING = 34, OUTER = 41, ARROW = 36, GAP = 9, NEAR = 5;
    private static final int STEPS = 48;
    /** A ring seen from its edge cannot be followed around, only along. */
    private static final float EDGE = 0.25f;

    private Vector3f axis(int i) {
        return i == FREE ? sight.way(at) : axes[i];
    }

    /** The point of a ring at step {@code i}. */
    private Vector3f ring(int axis, int i, float scale) {
        Vector3f a = axis(axis), u = new Vector3f(a).cross(Math.abs(a.y) < 0.9f ? Sight.UP : Sight.SIDE);
        float r = (axis == FREE ? OUTER : RING) / scale;
        return new Quaternionf()
                .rotationAxis((float) (Math.PI * 2 * i / STEPS), a)
                .transform(u.normalize(r))
                .add(at);
    }

    /** Which handle is under the mouse; the side that looks to the eye goes first. */
    int over(double mx, double my) {
        float[] middle = sight.spot(at);
        if (middle == null) return NONE;
        int best = NONE;
        double near = NEAR;
        if (!turns) {
            if (axes[0] != null && Math.hypot(mx - middle[0], my - middle[1]) < 6) return FREE;
            for (int i = 0; i < 3; i++) {
                float[] tip = arrow(i, middle);
                double far = tip == null ? 99 : apart(mx, my, middle, tip);
                if (far >= near || Math.hypot(mx - middle[0], my - middle[1]) < 6) continue;
                near = far;
                best = i;
            }
            return best;
        }
        float scale = sight.scale(at);
        for (int i = 0; i <= FREE; i++) {
            if (i < FREE && axes[i] == null) continue;
            float[] last = null;
            for (int k = 0; k <= STEPS; k++) {
                Vector3f p = ring(i, k, scale);
                float[] s = sight.spot(p);
                boolean back = i < FREE && back(p, i);
                if (last != null && s != null) {
                    double far = apart(mx, my, last, s) + (back ? 2.5 : 0);
                    if (far < near) {
                        near = far;
                        best = i;
                    }
                }
                last = s;
            }
        }
        return best;
    }

    private boolean back(Vector3f p, int axis) {
        Vector3f way = sight.way(at);
        return Math.abs(axes[axis].dot(way)) < 0.97f && new Vector3f(p).sub(at).dot(way) > 0.01f;
    }

    /** The end of an arrow, or null when it points at the eye. */
    private float[] arrow(int i, float[] middle) {
        if (axes[i] == null) return null;
        float[] tip =
                sight.spot(new Vector3f(axes[i]).mul(ARROW / sight.scale(at)).add(at));
        return tip == null || Math.hypot(tip[0] - middle[0], tip[1] - middle[1]) < GAP + 5 ? null : tip;
    }

    /** From a point to a piece of a line. */
    static double apart(double x, double y, float[] a, float[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1], n = dx * dx + dy * dy;
        double u = n == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / n));
        return Math.hypot(x - a[0] - u * dx, y - a[1] - u * dy);
    }

    // --- pulling ---

    /** How many degrees around an axis the mouse went from one place to another. */
    float turned(int axis, double x0, double y0, double x1, double y1) {
        Vector3f a = axis(axis);
        if (Math.abs(a.dot(sight.way(at))) >= EDGE) {
            Vector3f p = onPlane(a, x0, y0), q = onPlane(a, x1, y1);
            if (p != null && q != null && p.length() > 0.05f && q.length() > 0.05f)
                return (float)
                        Math.toDegrees(Math.atan2(new Vector3f(p).cross(q).dot(a), p.dot(q)));
        }
        // along the ring where the mouse was
        float scale = sight.scale(at);
        Vector3f nearest = null;
        double best = Double.MAX_VALUE;
        for (int k = 0; k < STEPS; k++) {
            Vector3f p = ring(axis, k, scale);
            float[] s = sight.spot(p);
            double far = s == null ? Double.MAX_VALUE : Math.hypot(s[0] - x0, s[1] - y0);
            if (axis < FREE && back(p, axis)) far += 4;
            if (far >= best) continue;
            best = far;
            nearest = p;
        }
        if (nearest == null) return 0;
        Vector3f on = new Quaternionf()
                .rotationAxis((float) Math.toRadians(2), a)
                .transform(new Vector3f(nearest).sub(at))
                .add(at);
        float[] s = sight.spot(nearest), t = sight.spot(on);
        if (s == null || t == null) return 0;
        double dx = t[0] - s[0], dy = t[1] - s[1], n = Math.hypot(dx, dy);
        if (n < 1e-3) return 0;
        return (float) (((x1 - x0) * dx + (y1 - y0) * dy) / n * 2 / Math.max(n, Math.toRadians(1) * RING));
    }

    /** The point under the mouse on the plane of a ring, from its middle. */
    private Vector3f onPlane(Vector3f normal, double x, double y) {
        Vector3f way = sight.way(x, y), from = sight.from(x, y).sub(at);
        float down = way.dot(normal);
        return Math.abs(down) < 0.05f ? null : from.add(way.mul(-from.dot(normal) / down));
    }

    /** How far the mouse pulled from one place to another: along an axis, or across the view. */
    Vector3f moved(int axis, double x0, double y0, double x1, double y1) {
        if (axis == FREE) {
            Vector3f across = sight.way(at), p = onPlane(across, x0, y0), q = onPlane(across, x1, y1);
            return p == null || q == null ? new Vector3f() : q.sub(p);
        }
        Float p = along(axes[axis], x0, y0), q = along(axes[axis], x1, y1);
        return p == null || q == null ? new Vector3f() : new Vector3f(axes[axis]).mul(q - p);
    }

    /** The point of an axis nearest; null when the axis looks into the eye and a hair would be a mile. */
    private Float along(Vector3f a, double x, double y) {
        Vector3f way = sight.way(x, y), from = sight.from(x, y).sub(at);
        float same = way.dot(a), rest = 1 - same * same;
        return rest < 0.1f ? null : (from.dot(a) - from.dot(way) * same) / rest;
    }

    // --- drawing ---

    /** {@code hot} is the handle under the mouse or in the hand; while one is {@code held}, the others go. */
    void render(GuiGraphics g, int hot, boolean held) {
        float[] middle = sight.spot(at);
        if (middle == null) return;
        if (turns) {
            float scale = sight.scale(at);
            for (int i = FREE; i >= 0; i--) if (!held || i == hot) ring(g, i, scale, i == hot);
        } else {
            for (int i = 0; i < 3; i++) {
                float[] tip = arrow(i, middle);
                if (tip == null || held && i != hot) continue;
                arrow(g, middle, tip, i == hot ? Ui.gold() : COLORS[i], i == hot);
            }
            if (axes[0] != null && (!held || hot == FREE))
                Ui.ring(g, middle[0], middle[1], 5, 1.2f, 0, 360, hot == FREE ? Ui.gold() : COLORS[FREE]);
        }
        g.flush();
    }

    private void ring(GuiGraphics g, int axis, float scale, boolean hot) {
        if (axis < FREE && axes[axis] == null) return;
        int color = hot ? Ui.gold() : axis == FREE ? Ui.fade(COLORS[FREE], 0.45f) : COLORS[axis];
        float w = hot ? 2 : axis == FREE ? 1 : 1.5f;
        float[] last = null;
        for (int k = 0; k <= STEPS; k++) {
            Vector3f p = ring(axis, k, scale);
            float[] s = sight.spot(p);
            boolean back = axis < FREE && back(p, axis);
            if (last != null && s != null)
                Strokes.line(g, last[0], last[1], s[0], s[1], w, back ? Ui.fade(color, 0.25f) : color);
            last = s;
        }
    }

    private static void arrow(GuiGraphics g, float[] from, float[] to, int color, boolean hot) {
        double n = Math.hypot(to[0] - from[0], to[1] - from[1]);
        float dx = (float) ((to[0] - from[0]) / n), dy = (float) ((to[1] - from[1]) / n);
        float x = to[0] - dx * 7, y = to[1] - dy * 7, half = hot ? 4 : 3.4f;
        Strokes.line(g, from[0] + dx * GAP, from[1] + dy * GAP, x, y, hot ? 2 : 1.5f, color);
        Strokes.head(g, to[0], to[1], x - dy * half, y + dx * half, x + dy * half, y - dx * half, color);
    }
}
