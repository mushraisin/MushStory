package dev.mce.editor;

import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** The time of an effect (D61): gold while new ones come, then the last ones fade. */
final class EffectStrip {
    static final int HEIGHT = 14;

    private int left, right, top, ticks;
    private double whole = 1;

    /** @param whole until nothing of it is left */
    void layout(int left, int right, int top, int ticks, double whole) {
        this.left = left;
        this.right = right;
        this.top = top;
        this.ticks = ticks;
        this.whole = Math.max(1, whole);
    }

    private float x(double t) {
        return (float) (left + 4 + (right - left - 8) * Math.min(1, t / whole));
    }

    double time(double mx) {
        return Math.clamp((mx - left - 4) / (right - left - 8), 0, 1) * whole;
    }

    boolean over(double mx, double my) {
        return my >= top && my < top + HEIGHT && mx >= left && mx < right;
    }

    boolean onEnd(double mx, double my) {
        return over(mx, my) && Math.abs(mx - x(ticks)) < 5;
    }

    void render(GuiGraphics g, Font font, double time, boolean near) {
        int low = top + HEIGHT;
        Ui.inset(g, left, top, right, low);
        float end = x(ticks), now = x(time);
        g.fill(left + 4, top + 5, Math.round(end), low - 5, Ui.fade(Ui.gold(), 0.45f));
        g.fill(Math.round(end), top + 5, right - 4, low - 5, 0x30FFFFFF);
        Strokes.line(g, end, top + 2, end, low - 2, 3, near ? Ui.text() : Ui.gold());
        Strokes.line(g, now, top + 1, now, low - 1, 1.5f, Ui.text());
        if (!near) return;
        String s = String.format(Locale.ROOT, "%.2f", ticks / 20.0).replaceAll("\\.?0+$", "");
        StageScreen.told(g, font, I18n.get("mce.editor.effect.length", s), (int) end - 40, top - 17);
    }
}
