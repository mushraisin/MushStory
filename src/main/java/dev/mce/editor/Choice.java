package dev.mce.editor;

import dev.mce.client.ui.Ui;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** A list that opens over a window to pick one line of. */
final class Choice {
    private static final int ROW = 13, MOST = 14;

    private List<String> lines = List.of();
    private IntConsumer to;
    private int x, y, w, first;

    void open(Font font, int x, int y, int screenW, int screenH, List<String> lines, IntConsumer to) {
        this.lines = lines;
        this.to = to;
        first = 0;
        w = lines.stream().mapToInt(font::width).max().orElse(40) + 14;
        this.x = Math.max(2, Math.min(x, screenW - w - 4));
        this.y = Math.max(2, Math.min(y, screenH - high() - 4));
    }

    boolean open() {
        return to != null;
    }

    void close() {
        to = null;
    }

    private int shown() {
        return Math.min(MOST, lines.size());
    }

    private int high() {
        return shown() * ROW + 6;
    }

    private int at(double mx, double my) {
        int i = (int) Math.floor((my - y - 3) / ROW);
        return mx < x || mx >= x + w || i < 0 || i >= shown() ? -1 : i + first;
    }

    /** True when the list was open; a click beside it only closes it. */
    boolean click(double mx, double my) {
        if (to == null) return false;
        int i = at(mx, my);
        IntConsumer tell = to;
        to = null;
        if (i >= 0) tell.accept(i);
        return true;
    }

    boolean scroll(double dy) {
        if (to == null) return false;
        first = Math.clamp(first - (int) Math.signum(dy), 0, lines.size() - shown());
        return true;
    }

    void render(GuiGraphics g, Font font, int mx, int my) {
        if (to == null) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x, y, x + w, y + high(), 0xFF000000 | Ui.inset());
        Ui.panel(g, x, y, x + w, y + high());
        int over = at(mx, my);
        for (int i = first; i < first + shown(); i++) {
            int top = y + 3 + (i - first) * ROW;
            if (i == over) g.fill(x + 2, top, x + w - 2, top + ROW, Ui.picked());
            g.drawString(font, lines.get(i), x + 7, top + 3, i == over ? Ui.text() : Ui.soft(), false);
        }
        g.pose().popPose();
    }
}
