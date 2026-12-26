package dev.mce.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/** Lines and shapes at any angle with smooth edges, for things drawn over a figure. */
public final class Strokes {
    private Strokes() {}

    /** A straight line {@code w} units wide. */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float w, int color) {
        float dx = x1 - x0, dy = y1 - y0, n = Mth.sqrt(dx * dx + dy * dy);
        if (n < 0.01f || color >>> 24 == 0) return;
        float soft = 0.5f / Icon.dots(g), px = -dy / n, py = dx / n;
        float in = Math.max(0, w / 2 - soft), out = w / 2 + soft;
        int clear = color & 0xFFFFFF;
        band(g, x0, y0, x1, y1, px, py, -out, -in, clear, color);
        if (in > 0) band(g, x0, y0, x1, y1, px, py, -in, in, color, color);
        band(g, x0, y0, x1, y1, px, py, in, out, color, clear);
    }

    private static void band(
            GuiGraphics g,
            float x0,
            float y0,
            float x1,
            float y1,
            float px,
            float py,
            float a,
            float b,
            int ca,
            int cb) {
        quad(
                g,
                new float[] {
                    x0 + px * a,
                    y0 + py * a,
                    x0 + px * b,
                    y0 + py * b,
                    x1 + px * b,
                    y1 + py * b,
                    x1 + px * a,
                    y1 + py * a
                },
                ca,
                cb,
                cb,
                ca);
    }

    /** A filled shape of four corners given in a row around it. */
    public static void quad(GuiGraphics g, float[] xy, int c0, int c1, int c2, int c3) {
        float turn = 0;
        for (int i = 0; i < 4; i++) {
            int k = (i + 1) % 4;
            turn += xy[2 * i] * xy[2 * k + 1] - xy[2 * k] * xy[2 * i + 1];
        }
        int[] colors = {c0, c1, c2, c3};
        var out = g.bufferSource().getBuffer(RenderType.gui());
        var at = g.pose().last().pose();
        for (int i = 0; i < 4; i++) { // the game only draws shapes that go round this way
            int k = turn < 0 ? i : 3 - i;
            out.addVertex(at, xy[2 * k], xy[2 * k + 1], 0).setColor(colors[k]);
        }
    }

    /** A triangle with smooth edges. */
    public static void head(GuiGraphics g, float x0, float y0, float x1, float y1, float x2, float y2, int color) {
        quad(g, new float[] {x0, y0, x1, y1, x2, y2, x2, y2}, color, color, color, color);
        line(g, x0, y0, x1, y1, 0.6f, color);
        line(g, x1, y1, x2, y2, 0.6f, color);
        line(g, x2, y2, x0, y0, 0.6f, color);
    }
}
