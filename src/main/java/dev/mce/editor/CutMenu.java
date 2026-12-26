package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** The menu of the right button (D184): what can be done with what is under the mouse, and with which keys. */
final class CutMenu {
    /** One thing to do; without a picture it is a line between two groups. */
    record Line(Icon icon, String words, String keys, Runnable does) {
        static final Line GAP = new Line(null, "", "", null);
    }

    private static final int ROW = 13, GAP = 5, PAD = 4;

    private List<Line> lines = List.of();
    private double atX, atY;
    private int x, y, w;
    /** Whom it is about, or "". */
    private String title = "";

    void open(double mx, double my, List<Line> lines) {
        open("", mx, my, lines);
    }

    void open(String title, double mx, double my, List<Line> lines) {
        this.title = title;
        this.lines = lines;
        atX = mx;
        atY = my;
        w = 0;
    }

    boolean visible() {
        return !lines.isEmpty();
    }

    void close() {
        lines = List.of();
    }

    private static int tall(Line l) {
        return l.icon == null ? GAP : ROW;
    }

    private int head() {
        return title.isEmpty() ? 0 : ROW + 1;
    }

    private Line at(double mx, double my) {
        int top = y + PAD + head();
        for (Line l : lines) {
            if (l.icon != null && mx >= x && mx < x + w && my >= top && my < top + ROW) return l;
            top += tall(l);
        }
        return null;
    }

    /** Any click ends it. */
    boolean click(double mx, double my) {
        if (!visible()) return false;
        Line l = at(mx, my);
        close();
        if (l != null) l.does.run();
        return true;
    }

    boolean key(int code) {
        if (!visible()) return false;
        close();
        return code == GLFW.GLFW_KEY_ESCAPE;
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (!visible()) return;
        int h = 2 * PAD + head(), words = Math.max(0, font.width(title) - 13), keys = 0;
        for (Line l : lines) {
            h += tall(l);
            words = Math.max(words, font.width(l.words));
            keys = Math.max(keys, font.width(l.keys));
        }
        w = 18 + words + (keys > 0 ? 14 + keys : 0) + 8;
        x = (int) Math.min(atX, g.guiWidth() - w - 3);
        y = (int) Math.min(atY, g.guiHeight() - h - 3);
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, Ui.deep(0xFF)); // nothing shines through
        Ui.panel(g, x, y, x + w, y + h);
        int top = y + PAD + head();
        if (!title.isEmpty()) {
            g.drawString(font, title, x + 6, y + PAD + 2, Ui.gold(), false);
            g.fill(x + 6, top - 2, x + w - 6, top - 1, Ui.line());
        }
        Line on = at(mx, my);
        for (Line l : lines) {
            if (l.icon == null) g.fill(x + 6, top + 2, x + w - 6, top + 3, Ui.line());
            else {
                if (l == on) g.fill(x + 2, top, x + w - 2, top + ROW, Ui.picked());
                l.icon.draw(g, x + 5, top + 2, l == on ? Ui.gold() : Ui.soft());
                g.drawString(font, l.words, x + 18, top + 3, l == on ? 0xFFFFFFFF : Ui.text(), false);
                g.drawString(font, l.keys, x + w - 7 - font.width(l.keys), top + 3, Ui.muted(), false);
            }
            top += tall(l);
        }
        g.pose().popPose();
    }
}
