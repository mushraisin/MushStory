package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector3f;

/** What can be pulled in the picture of an effect (D61): the arrow of the way, and the sides of the place they come from. */
final class EffectGrips {
    private static final int NONE = -1, WAY = 3;
    private static final int[] COLORS = {0xFFF2606A, 0xFF7ED36B, 0xFF5C9DF5};
    /** One block of the arrow is so many blocks per second. */
    private static final double SPEED = 2;

    private static final float APART = 14, NEAR = 7;

    private final EffectStage stage;
    private JsonObject layer;
    private int held = NONE;
    private double fromX, fromY;
    private double[] start;
    private boolean moved;

    EffectGrips(EffectStage stage) {
        this.stage = stage;
    }

    void show(JsonObject layer) {
        this.layer = layer;
    }

    boolean busy() {
        return held != NONE;
    }

    private Place here() {
        return stage.at(0);
    }

    private double[] area() {
        return EffectFields.three(layer, "area");
    }

    private double[] way() {
        return EffectFields.three(layer, "way");
    }

    private static V3 axis(int i, double by) {
        return new V3(i == 0 ? by : 0, i == 1 ? by : 0, i == 2 ? by : 0);
    }

    /** The end of the arrow; without a way it waits a little above the middle. */
    private float[] tip() {
        double[] w = way();
        boolean none = w[0] == 0 && w[1] == 0 && w[2] == 0;
        return stage.spot(here().point(none ? new V3(0, 0.5, 0) : new V3(w[0] / SPEED, w[1] / SPEED, w[2] / SPEED)));
    }

    /** The grip of one side stands a little off it. */
    private float[] side(int i) {
        float[] mid = stage.spot(here().point(V3.ZERO)), at = stage.spot(here().point(axis(i, area()[i] / 2)));
        float[] far = stage.spot(here().point(axis(i, 1)));
        float dx = far[0] - mid[0], dy = far[1] - mid[1], n = (float) Math.hypot(dx, dy);
        if (n < 3) return null; // it goes straight to the viewer
        return new float[] {at[0] + dx / n * APART, at[1] + dy / n * APART};
    }

    private int at(double mx, double my) {
        if (layer == null) return NONE;
        float[] t = tip();
        if (Math.hypot(mx - t[0], my - t[1]) < NEAR) return WAY;
        for (int i = 0; i < 3; i++) {
            float[] s = side(i);
            if (s != null && Math.hypot(mx - s[0], my - s[1]) < NEAR) return i;
        }
        return NONE;
    }

    boolean grab(double mx, double my) {
        held = at(mx, my);
        if (held == NONE) return false;
        fromX = mx;
        fromY = my;
        moved = false;
        start = held == WAY ? way() : area();
        if (held == WAY && start[0] == 0 && start[1] == 0 && start[2] == 0) start[1] = 0.5 * SPEED;
        return true;
    }

    /** {@code begin} is called before the first change. */
    boolean drag(double mx, double my, Runnable begin) {
        if (held == NONE) return false;
        if (!moved && Math.hypot(mx - fromX, my - fromY) < 2) return true;
        if (!moved) begin.run();
        moved = true;
        float dx = (float) (mx - fromX), dy = (float) (my - fromY), unit = stage.unit();
        if (held == WAY) {
            Vector3f by = stage.figure.back(new Vector3f(dx / unit, -dy / unit, 0));
            V3 own = here().back(new V3(by.x, by.y, by.z));
            double[] to = {start[0] + own.x() * SPEED, start[1] + own.y() * SPEED, start[2] + own.z() * SPEED};
            double all = Math.sqrt(to[0] * to[0] + to[1] * to[1] + to[2] * to[2]);
            for (int i = 0; i < 3; i++) {
                if (Math.abs(to[i]) < 0.12 || all < 0.25) to[i] = 0; // easy to make straight, or none
                to[i] = Math.clamp(to[i], -60, 60);
            }
            EffectFields.three(layer, "way", to);
            return true;
        }
        float[] mid = stage.spot(here().point(V3.ZERO)), far = stage.spot(here().point(axis(held, 1)));
        float ax = far[0] - mid[0], ay = far[1] - mid[1];
        double along = (dx * ax + dy * ay) / (ax * ax + ay * ay);
        double[] to = start.clone();
        to[held] = Math.clamp(to[held] + along * 2, 0, 64);
        if (to[held] < 0.05) to[held] = 0;
        EffectFields.three(layer, "area", to);
        return true;
    }

    void release() {
        held = NONE;
    }

    // --- drawing ---

    /** What the grip under the mouse is for, as the end of a translation key, or null. */
    String told(double mx, double my) {
        int at = held != NONE ? held : at(mx, my);
        return at == NONE ? null : at == WAY ? "way" : "area";
    }

    void render(GuiGraphics g, double mx, double my) {
        if (layer == null) return;
        int hot = held != NONE ? held : at(mx, my);
        double[] a = area();
        outline(g, a);
        float[] mid = stage.spot(here().point(V3.ZERO)), tip = tip();
        for (int i = 0; i < 3; i++) {
            float[] s = side(i);
            if (s == null) continue;
            float[] from = stage.spot(here().point(axis(i, a[i] / 2)));
            int color = hot == i ? Ui.gold() : COLORS[i];
            Strokes.line(g, from[0], from[1], s[0], s[1], 1, Ui.fade(color, 0.6f));
            Ui.disc(g, s[0], s[1], hot == i ? 4 : 3, color);
        }
        double[] w = way();
        boolean none = w[0] == 0 && w[1] == 0 && w[2] == 0;
        int color = hot == WAY ? Ui.gold() : none ? 0x90F4F0E8 : Ui.text();
        Strokes.line(g, mid[0], mid[1], tip[0], tip[1], none ? 1 : 2, color);
        if (none) Ui.ring(g, tip[0], tip[1], 4, 1.2f, 0, 360, color);
        else {
            float dx = tip[0] - mid[0], dy = tip[1] - mid[1], n = Math.max(1, (float) Math.hypot(dx, dy));
            float ux = dx / n * 5, uy = dy / n * 5;
            float[] head = {
                tip[0] + ux,
                tip[1] + uy,
                tip[0] - ux - uy,
                tip[1] - uy + ux,
                tip[0] - ux,
                tip[1] - uy,
                tip[0] - ux + uy,
                tip[1] - uy - ux
            };
            Strokes.quad(g, head, color, color, color, color);
        }
        g.flush();
    }

    private void outline(GuiGraphics g, double[] a) {
        String from = layer.has("from") ? layer.get("from").getAsString() : "ball";
        int color = 0x60F0C27B;
        double x = a[0] / 2, y = a[1] / 2, z = a[2] / 2;
        if (from.equals("box")) {
            for (int i = 0; i < 4; i++) {
                double s = i < 2 ? -1 : 1, t = i % 2 == 0 ? -1 : 1;
                line(g, new V3(-x, s * y, t * z), new V3(x, s * y, t * z), color);
                line(g, new V3(s * x, -y, t * z), new V3(s * x, y, t * z), color);
                line(g, new V3(s * x, t * y, -z), new V3(s * x, t * y, z), color);
            }
            return;
        }
        int n = 32;
        for (int i = 0; i < n; i++) {
            double p = 2 * Math.PI * i / n, q = 2 * Math.PI * (i + 1) / n;
            double cp = Math.cos(p), sp = Math.sin(p), cq = Math.cos(q), sq = Math.sin(q);
            if (from.equals("ring")) {
                for (int up = -1; up <= 1; up += 2)
                    line(g, new V3(x * cp, up * y, z * sp), new V3(x * cq, up * y, z * sq), color);
                continue;
            }
            line(g, new V3(x * cp, 0, z * sp), new V3(x * cq, 0, z * sq), color);
            line(g, new V3(x * cp, y * sp, 0), new V3(x * cq, y * sq, 0), color);
            line(g, new V3(0, y * sp, z * cp), new V3(0, y * sq, z * cq), color);
        }
    }

    private void line(GuiGraphics g, V3 a, V3 b, int color) {
        float[] p = stage.spot(here().point(a)), q = stage.spot(here().point(b));
        Strokes.line(g, p[0], p[1], q[0], q[1], 1, color);
    }
}
