package dev.mce.client.ui;

import dev.mce.data.model.Stars;
import net.minecraft.client.gui.GuiGraphics;

/** A constellation in a window (D104). */
public final class StarChart {
    private StarChart() {}

    /**
     * In whole dots; {@code x, y} is the upper left corner, {@code step} dots are from one place of the grid to the next.
     *
     * @param lit so many stars shine
     * @param old so many did before
     * @param flash how new that is, 1 to 0
     */
    public static void draw(
            GuiGraphics g, Stars s, int x, int y, int step, int lit, int old, float flash, float alpha) {
        g.drawManaged(() -> all(g, s, x, y, step, lit, old, flash, alpha));
    }

    private static void all(
            GuiGraphics g, Stars s, int x, int y, int step, int lit, int old, float flash, float alpha) {
        for (Stars.Line l : s.lines()) {
            boolean on = l.a() < lit && l.b() < lit;
            Stars.Star a = s.stars().get(l.a()), b = s.stars().get(l.b());
            int ax = x + a.x() * step, ay = y + a.y() * step, bx = x + b.x() * step, by = y + b.y() * step;
            int n = Math.max(Math.abs(bx - ax), Math.abs(by - ay));
            for (int i = 3; i < n - 2; i++) {
                int px = Math.round(ax + (bx - ax) * i / (float) n), py = Math.round(ay + (by - ay) * i / (float) n);
                g.fill(px, py, px + 1, py + 1, Ui.fade(on ? 0xFF3F74C8 : 0xFF2A3354, alpha));
            }
        }
        for (int i = 0; i < s.stars().size(); i++) {
            int px = x + s.stars().get(i).x() * step, py = y + s.stars().get(i).y() * step;
            boolean on = i < lit, now = flash > 0 && i >= Math.min(lit, old) && i < Math.max(lit, old);
            int core = now && on ? 0xFFFFF0CC : on ? 0xFFEAF7FF : 0xFF6C7AA8, arm = now && on ? 0xFFFFB65A : 0xFF7DB4FF;
            if (on || now) {
                float a = alpha * (now && !on ? flash : 1);
                int r = now ? 1 + Math.round(flash * 2) : 1;
                g.fill(px - r - 1, py - 1, px + r + 2, py + 2, Ui.fade(arm, a * 0.16f));
                g.fill(px - 1, py - r - 1, px + 2, py + r + 2, Ui.fade(arm, a * 0.16f));
                g.fill(px - r, py, px + r + 1, py + 1, Ui.fade(arm, a));
                g.fill(px, py - r, px + 1, py + r + 1, Ui.fade(arm, a));
            }
            g.fill(px, py, px + 1, py + 1, Ui.fade(core, alpha));
        }
    }
}
