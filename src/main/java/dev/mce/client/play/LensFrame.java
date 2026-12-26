package dev.mce.client.play;

import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Lens.Body;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The thing itself around the picture (D115); its pieces are painted by tools/make_lens.py. */
final class LensFrame {
    /** What stands on it. */
    record Shown(Body body, float left, boolean fuel, float near, double nearest, float zoom, int seconds, int color) {}

    private static final int L = 22, R = 22, T = 14, B = 20, W = 124, H = 98, ALL_W = 232, ALL_H = 98;
    private static final int SIDE = 62, LONG = 64, CORNER = 24;

    private LensFrame() {}

    /** @param raised 0 to 1: it comes up from below */
    static void draw(GuiGraphics g, float raised, float sway, Shown s) {
        int w = g.guiWidth(), h = g.guiHeight();
        float up = 1 - (1 - raised) * (1 - raised);
        int down = Math.round((1 - up) * h * 1.05f + sway);
        if (s.body == Body.NONE) {
            round(g, w, h, up);
            return;
        }
        int x0 = 6, y0 = 4 + down, x1 = w - 6, y1 = h - 4 + down;
        // what is beside it is out of sight
        int dark = Ui.fade(Tint.LENS_DARK.now(), up);
        g.fill(0, 0, w, Math.min(h, y0 + 5), dark);
        g.fill(0, Math.max(0, y1 - 5), w, h, dark);
        g.fill(0, y0 + 5, x0 + 5, y1 - 5, dark);
        g.fill(x1 - 5, y0 + 5, w, y1 - 5, dark);
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/lens/" + s.body.id + ".png");
        body(g, file, x0, y0, x1, y1);
        if (raised < 0.6f) {
            g.fill(x0 + L, y0 + T, x1 - R, y1 - B, Tint.LENS_DARK.now()); // still off
            return;
        }
        lights(g, s, x0, y0, x1, y1);
    }

    private static void body(GuiGraphics g, ResourceLocation f, int x0, int y0, int x1, int y1) {
        int mw = W - L - R, mh = H - T - B;
        for (int x = x0 + L; x < x1 - R; x += mw) {
            int n = Math.min(mw, x1 - R - x);
            piece(g, f, x, y0, L, 0, n, T);
            piece(g, f, x, y1 - B, L, H - B, n, B);
        }
        for (int y = y0 + T; y < y1 - B; y += mh) {
            int n = Math.min(mh, y1 - B - y);
            piece(g, f, x0, y, 0, T, L, n);
            piece(g, f, x1 - R, y, W - R, T, R, n);
        }
        piece(g, f, x0, y0, 0, 0, L, T);
        piece(g, f, x1 - R, y0, W - R, 0, R, T);
        piece(g, f, x0, y1 - B, 0, H - B, L, B);
        piece(g, f, x1 - R, y1 - B, W - R, H - B, R, B);
        int cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        piece(g, f, x0, cy - SIDE / 2, W, 0, L, SIDE);
        piece(g, f, x1 - R, cy - SIDE / 2, W + L, 0, R, SIDE);
        piece(g, f, cx - LONG / 2, y0, W + L + R, 0, LONG, 20);
        piece(g, f, cx - LONG / 2, y1 - B, W + L + R, 20, LONG, B);
        for (int k = 0; k < 4; k++) { // one corner, turned over for the others
            boolean right = (k & 1) == 1, low = k > 1;
            int x = right ? x1 - CORNER : x0, y = low ? y1 - CORNER : y0;
            float u = W + L + R, v = 40;
            g.blit(
                    f,
                    x,
                    y,
                    CORNER,
                    CORNER,
                    right ? u + CORNER : u,
                    low ? v + CORNER : v,
                    right ? -CORNER : CORNER,
                    low ? -CORNER : CORNER,
                    ALL_W,
                    ALL_H);
        }
    }

    private static void piece(GuiGraphics g, ResourceLocation f, int x, int y, int u, int v, int w, int h) {
        g.blit(f, x, y, u, v, w, h, ALL_W, ALL_H);
    }

    // --- what it tells ---

    private static void lights(GuiGraphics g, Shown s, int x0, int y0, int x1, int y1) {
        Font font = Minecraft.getInstance().font;
        int cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, ink = 0xFF000000 | Ui.mix(0xFFFFFFFF, 0xFF000000 | s.color, 0.35f);
        int left = x0 + L + 8, right = x1 - R - 8, top = y0 + T + 7, low = y1 - B - 14;
        boolean blink = s.seconds % 2 == 0, on = s.left > 0;
        switch (s.body) {
            case CAMCORDER -> {
                if (s.fuel) battery(g, right - 17, top, s.left, blink, ink);
                if (!on) return;
                if (blink) dot(g, left, top + 1);
                g.drawString(font, "REC", left + 9, top, ink, false);
                String time = String.format(java.util.Locale.ROOT, "%02d:%02d", s.seconds / 60 % 100, s.seconds % 60);
                g.drawString(font, time, left, low, ink, false);
                String near = String.format(java.util.Locale.ROOT, "x%.1f", s.zoom);
                g.drawString(font, near, right - font.width(near), low, ink, false);
                int thin = Ui.fade(ink, 0.5f);
                for (int k = 0; k < 4; k++) { // the middle of the picture
                    int dx = k % 2 == 0 ? -1 : 1, dy = k < 2 ? -1 : 1, x = cx + dx * 34, y = cy + dy * 22;
                    g.fill(Math.min(x, x - dx * 7), y, Math.max(x, x - dx * 7) + 1, y + 1, thin);
                    g.fill(x, Math.min(y, y - dy * 5), x + 1, Math.max(y, y - dy * 5) + 1, thin);
                }
            }
            case SPIRIT -> {
                // an ember in the brass that grows when somebody is near
                int half = Math.round(17 * Mth.clamp(s.near, 0, 1)), y = y1 - B + 9;
                for (int i = -half; i < half; i++) {
                    float k = 1 - Math.abs(i + 0.5f) / Math.max(1, half);
                    int c = Ui.mix(0xFF7A3410, 0xFFFFE6A0, k);
                    g.fill(cx + i, y + (k > 0.25f ? 0 : 1), cx + i + 1, y + (k > 0.25f ? 4 : 3), c);
                }
            }
            case SCANNER -> {
                int cells = s.fuel ? (int) Math.ceil(s.left * 5) : 5, x = x1 - R + 8, y = cy - SIDE / 2 + 5;
                for (int i = 0; i < cells; i++) {
                    if (cells == 1 && s.fuel && !blink) break;
                    int c = cells == 1 ? 0xFFE0482E : 0xFFF0963C, at = y + (4 - i) * 6;
                    g.fill(x, at, x + 6, at + 4, c);
                    g.fill(x, at, x + 6, at + 1, Ui.mix(c, 0xFFFFFFFF, 0.45f));
                }
                if (!on || s.nearest > 99) return;
                String far = (int) Math.round(s.nearest) + "";
                g.drawString(font, far, cx - font.width(far) / 2, top, ink, false);
                for (int d = -1; d <= 1; d += 2)
                    for (int i = 0; i < 3; i++) {
                        int x2 = cx + d * (12 + i * 4);
                        g.fill(x2, top + 1 + i, x2 + 1, top + 6 - i, Ui.fade(ink, s.near > i / 3f ? 1 : 0.25f));
                    }
            }
            default -> {}
        }
    }

    private static void dot(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 5, y + 6, 0xFFE8402E);
        g.fill(x, y + 1, x + 6, y + 5, 0xFFE8402E);
        g.fill(x + 1, y + 1, x + 3, y + 2, 0xFFFFA08C);
    }

    private static void battery(GuiGraphics g, int x, int y, float left, boolean blink, int ink) {
        int cells = (int) Math.ceil(left * 4);
        if (left <= 0 && !blink) return;
        g.fill(x, y, x + 15, y + 1, ink);
        g.fill(x, y + 7, x + 15, y + 8, ink);
        g.fill(x, y + 1, x + 1, y + 7, ink);
        g.fill(x + 14, y + 1, x + 15, y + 7, ink);
        g.fill(x + 15, y + 2, x + 17, y + 6, ink);
        for (int i = 0; i < cells; i++) {
            if (cells == 1 && !blink) break;
            g.fill(x + 2 + i * 3, y + 2, x + 4 + i * 3, y + 6, cells == 1 ? 0xFFE8402E : ink);
        }
    }

    /** Only a round glass: dark to the sides. */
    private static void round(GuiGraphics g, int w, int h, float a) {
        double r = Math.min(w, h) * 0.47 * (0.4 + 0.6 * a);
        int step = 2, dark = Ui.fade(Tint.LENS_DARK.now(), a);
        for (int y = 0; y < h; y += step) {
            double d = y + 1 - h / 2.0, half = r * r > d * d ? Math.sqrt(r * r - d * d) : 0;
            int in = (int) Math.round((w / 2.0 - half) / step) * step;
            g.fill(0, y, in, y + step, dark);
            g.fill(w - in, y, w, y + step, dark);
        }
    }
}
