package dev.mce.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Ornaments of the windows (D68): golden corners, diamonds, headings with lines, a faint weave. All edges are smooth. */
public final class Deco {
    private static final ResourceLocation WEAVE =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/weave.png");
    /** How large one tile of the weave is on the screen. */
    private static final int TILE = 32;

    private Deco() {}

    /** A small square on its corner. */
    public static void diamond(GuiGraphics g, float cx, float cy, float r, int color) {
        float soft = 0.7f / Icon.dots(g), in = Math.max(0, r - soft), out = r + soft;
        var to = g.bufferSource().getBuffer(RenderType.gui());
        var at = g.pose().last().pose();
        int clear = color & 0xFFFFFF;
        float[] x = {0, 1, 0, -1}, y = {-1, 0, 1, 0};
        for (int i = 0; i < 4; i++) {
            int k = (i + 1) % 4;
            to.addVertex(at, cx + x[i] * out, cy + y[i] * out, 0).setColor(clear);
            to.addVertex(at, cx + x[i] * in, cy + y[i] * in, 0).setColor(color);
            to.addVertex(at, cx + x[k] * in, cy + y[k] * in, 0).setColor(color);
            to.addVertex(at, cx + x[k] * out, cy + y[k] * out, 0).setColor(clear);
            to.addVertex(at, cx + x[i] * in, cy + y[i] * in, 0).setColor(color);
            to.addVertex(at, cx, cy, 0).setColor(color);
            to.addVertex(at, cx, cy, 0).setColor(color);
            to.addVertex(at, cx + x[k] * in, cy + y[k] * in, 0).setColor(color);
        }
        g.flush();
    }

    /** A pattern like woven cloth, hardly seen, so that large surfaces are not empty. */
    static void weave(GuiGraphics g, int x0, int y0, int x1, int y1, float alpha) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blit(WEAVE, x0, y0, 0, 0, x1 - x0, y1 - y0, TILE, TILE);
        g.setColor(1, 1, 1, 1);
    }

    /** Lines along both sides of each corner that fade away, and a diamond in it. */
    static void corners(GuiGraphics g, int x0, int y0, int x1, int y1, int reach, int color, float alpha) {
        int[] xs = {x0, x1 - 1}, ys = {y0, y1 - 1};
        for (int i = 0; i < 2; i++) {
            for (int k = 0; k < 2; k++) {
                int x = xs[i], y = ys[k], dx = i == 0 ? 1 : -1, dy = k == 0 ? 1 : -1;
                Ui.rule(g, i == 0 ? x : x + 1, x + dx * reach + (i == 0 ? 0 : 1), y, color, alpha * 1.25f);
                stem(g, x, k == 0 ? y : y + 1, y + dy * reach + (k == 0 ? 0 : 1), color, alpha);
                // a second, shorter line inside
                Ui.rule(g, x + dx * 3 + (i == 0 ? 0 : 1), x + dx * (reach / 2 + 3), y + dy * 3, color, alpha * 0.5f);
                stem(g, x + dx * 3, y + dy * 3 + (k == 0 ? 0 : 1), y + dy * (reach / 2 + 3), color, alpha * 0.4f);
                diamond(g, x + 0.5f, y + 0.5f, 2.6f, Ui.fade(color, alpha));
            }
        }
    }

    /** A line down or up that fades out at {@code to}. */
    static void stem(GuiGraphics g, int x, int from, int to, int color, float alpha) {
        int full = Ui.fade(color, alpha), clear = color & 0xFFFFFF;
        if (from < to) g.fillGradient(x, from, x + 1, to, full, clear);
        else g.fillGradient(x, to, x + 1, from, clear, full);
    }

    /** A line that is brightest in the middle, where a diamond sits. */
    public static void divide(GuiGraphics g, int cx, int y, int half, int color, float alpha) {
        Ui.rule(g, cx + 5, cx + half, y, color, alpha);
        Ui.rule(g, cx - 4, cx - half, y, color, alpha);
        diamond(g, cx + 0.5f, y + 0.5f, 2.4f, Ui.fade(color, alpha));
    }

    /** Words in the middle with a line and a diamond at both sides. */
    public static void heading(GuiGraphics g, Font font, String s, int cx, int y, int half, int color) {
        s = Ui.fit(font, s, half * 2);
        Ui.centered(g, font, s, cx + 0.5f, y, color);
        int in = (font.width(s) + 1) / 2 + 8, mid = y + Ui.INK / 2;
        if (half - in < 10) return;
        diamond(g, cx + in + 0.5f, mid + 0.5f, 2, color);
        diamond(g, cx - in + 0.5f, mid + 0.5f, 2, color);
        Ui.rule(g, cx + in + 4, cx + half, mid, color, 0.7f);
        Ui.rule(g, cx - in - 3, cx - half, mid, color, 0.7f);
    }

    /** The name of a window in its upper left corner, on a dark band that melts away. */
    public static void title(GuiGraphics g, Font font, String s, int x, int y) {
        int w = font.width(s) + 70;
        Ui.band(g, 0, x + w, y - 5, y + 12, Ui.deep(0xB0));
        Ui.rule(g, 0, x + w, y + 12, Ui.gold(), 0.7f);
        diamond(g, x + 1.5f, y + 3.5f, 2.6f, Ui.gold());
        g.drawString(font, s, x + 9, y, Ui.gold());
    }

    /** The light of a lamp above the upper edge. */
    static void glow(GuiGraphics g, int x0, int y0, int x1, int color, int down, float alpha) {
        int lit = Ui.fade(color, alpha), clear = color & 0xFFFFFF;
        g.fillGradient(x0, y0, x1, y0 + Mth.abs(down), lit, clear);
    }
}
