package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.function.Predicate;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** The skeleton as a tree on the left of the pose editors (D45). */
final class BoneTree {
    static final int WIDTH = 124;
    private static final int ROW = 11, X = 8, STEP = 6;
    private int top, bottom, first;

    void layout(int top, int bottom) {
        this.top = top;
        this.bottom = bottom;
        first = Math.max(0, Math.min(first, Part.ALL.size() - rows()));
    }

    private int rows() {
        return Math.max(1, (bottom - top - 6) / ROW);
    }

    boolean over(double mx, double my) {
        return mx >= X && mx < X + WIDTH && my >= top && my < bottom;
    }

    Part at(double mx, double my) {
        if (!over(mx, my) || my < top + 3) return null;
        int row = (int) (my - top - 3) / ROW + first;
        return row < Part.ALL.size() && row < first + rows() ? Part.ALL.get(row) : null;
    }

    void scroll(int by) {
        first += by;
    }

    /** Keeps the picked one in sight. */
    void show(Part p) {
        int i = Part.ALL.indexOf(p);
        if (i < first) first = i;
        if (i >= first + rows()) first = i - rows() + 1;
    }

    /** {@code keyed}: the key at the time mark says something about the part. */
    void render(GuiGraphics g, Font font, Part picked, Predicate<Part> keyed, double mx, double my) {
        int shown = Math.min(rows(), Part.ALL.size());
        Ui.panel(g, X, top, X + WIDTH, top + shown * ROW + 6);
        Part hot = at(mx, my);
        for (int i = 0; i < shown; i++) {
            Part p = Part.ALL.get(first + i);
            int y = top + 3 + i * ROW, x = X + 6 + p.depth() * STEP;
            if (p == picked || p == hot) g.fill(X + 1, y, X + WIDTH - 1, y + ROW, p == picked ? Ui.picked() : Ui.HOVER);
            for (int d = 1; d <= p.depth(); d++) g.fill(X + 2 + d * STEP, y, X + 3 + d * STEP, y + ROW, 0x20FFFFFF);
            int color = p == picked ? Ui.gold() : p.end() != null ? Ui.blue() : p.onFace() ? 0xFFC9A3F0 : Ui.muted();
            Icon icon = p.end() != null ? Icon.REACH : p.onFace() ? Icon.EYE : Icon.BONE;
            icon.draw(g, x + 4.5f, y + ROW / 2f, 7, 0, color, false);
            String name = Ui.fit(font, p.name().getString(), X + WIDTH - 9 - x - 11);
            g.drawString(font, name, x + 11, y + 2, p == picked ? Ui.text() : Ui.soft(), false);
            if (keyed.test(p)) Ui.disc(g, X + WIDTH - 6, y + ROW / 2f, 1.8f, Ui.gold());
        }
        if (Part.ALL.size() > shown) {
            int h = shown * ROW, y = top + 3 + h * first / Part.ALL.size();
            g.fill(X + WIDTH - 2, y, X + WIDTH - 1, y + h * shown / Part.ALL.size(), Ui.muted());
        }
    }
}
