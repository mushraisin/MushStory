package dev.mce.editor;

import dev.mce.client.ui.Ui;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * A line under the picture about what has just been done (D184), with a button for the other way to do it: the author
 * is never asked beforehand, and never left with something they did not want.
 */
final class Told {
    private static final int LONG = 6500; // milliseconds

    private String text = "", other = "";
    private Runnable does;
    private long since;
    private int x, y, w, button;

    void say(String text) {
        say(text, "", null);
    }

    void say(String text, String other, Runnable does) {
        this.text = text == null ? "" : text;
        this.other = other;
        this.does = does;
        since = Util.getMillis();
    }

    String text() {
        return text;
    }

    void none() {
        text = "";
    }

    private boolean shown() {
        boolean wrong = text.startsWith("!");
        return !text.isEmpty() && (wrong || Util.getMillis() - since < LONG);
    }

    boolean click(double mx, double my) {
        if (!shown() || mx < x || mx >= x + w || my < y || my >= y + 16) return false;
        Runnable then = mx >= button ? does : null;
        none();
        if (then != null) then.run();
        return true;
    }

    /** In the middle between {@code left} and {@code right}, its lower edge at {@code bottom}. */
    void render(GuiGraphics g, Font font, int left, int right, int bottom, double mx, double my) {
        if (!shown()) return;
        int more = does == null ? 0 : font.width(other) + 12;
        String s = Ui.fit(font, text, right - left - more - 24);
        w = font.width(s) + 12 + more;
        x = (left + right - w) / 2;
        y = bottom - 16;
        button = does == null ? x + w : x + w - more;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        Ui.panel(g, x, y, x + w, y + 16);
        g.drawString(font, s, x + 6, y + 5, text.startsWith("!") ? Ui.red() : Ui.text(), false);
        if (does != null) {
            boolean hot = mx >= button && mx < x + w && my >= y && my < y + 16;
            g.fill(button, y + 2, x + w - 2, y + 14, hot ? 0xFF4A5476 : 0xFF333B56);
            g.drawString(font, other, button + 5, y + 5, Ui.gold(), false);
        }
        g.pose().popPose();
    }
}
