package dev.mce.editor;

import dev.mce.client.ui.Ui;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Picks a colour with the mouse (D58): a field, a strip, ready ones below; or it is typed as #rrggbb. */
final class ColorBox {
    private static final int WIDTH = 132, FIELD = 64, CELL = 4, SWATCH = 10, ROWS = 2;
    static final int HEIGHT = 14 + FIELD + 12 + ROWS * (SWATCH + 2) + 18;

    /** Of hair, lips, skin and eyes, then the plain ones. */
    private static final int[] READY = {
        0x1B1512, 0x3B2417, 0x5C3A22, 0x8A5A33, 0xB98A4E, 0xE0C27A, 0xB4532A, 0x8E8E93, 0xA65A54, 0xC97B78, 0x6E2F2F,
        0x3E6FB0, 0x7FB2E0, 0x3F8A55, 0x7A9A3A, 0x6B4A2B, 0xC9A227, 0x7D4FB0, 0xC03A3A, 0xF4F4F4, 0x9A9FB0, 0x15161C
    };

    private IntConsumer to;
    private Runnable begin;
    private int x, y;
    private float hue, full, light;
    private int held; // 0 nothing, 1 the field, 2 the strip
    private String typed = "";

    /** @param begin before a change that is one step to undo */
    void open(int x, int y, int rgb, Runnable begin, IntConsumer to) {
        this.x = x;
        this.y = y;
        this.begin = begin;
        this.to = to;
        held = 0;
        take(rgb);
    }

    boolean open() {
        return to != null;
    }

    void close() {
        to = null;
        held = 0;
    }

    private void take(int rgb) {
        float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        if (hsb[1] > 0) hue = hsb[0]; // grey has none, the strip stays where it was
        full = hsb[1];
        light = hsb[2];
        typed = hex(rgb);
    }

    private int rgb() {
        return Mth.hsvToRgb(Math.min(hue, 0.9999f), full, light) & 0xFFFFFF;
    }

    static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06x", rgb);
    }

    boolean over(double mx, double my) {
        return open() && mx >= x && my >= y && mx < x + WIDTH && my < y + HEIGHT;
    }

    private int strip() {
        return y + 6 + FIELD + 4;
    }

    private int ready() {
        return strip() + 12;
    }

    /** True when the click was for this box; one beside it closes it. */
    boolean click(double mx, double my) {
        if (!open()) return false;
        if (!over(mx, my)) {
            close();
            return true;
        }
        int each = READY.length / ROWS;
        int cx = (int) Math.floor((mx - x - 6) / (SWATCH + 1)), cy = (int) Math.floor((my - ready()) / (SWATCH + 2));
        if (my >= y + 6 && my < y + 6 + FIELD) held = 1;
        else if (my >= strip() && my < strip() + 8) held = 2;
        else if (cx >= 0 && cx < each && cy >= 0 && cy < ROWS) {
            begin.run();
            take(READY[cy * each + cx]);
            to.accept(rgb());
            return true;
        }
        if (held != 0) {
            begin.run();
            drag(mx, my);
        }
        return true;
    }

    boolean drag(double mx, double my) {
        if (held == 0) return false;
        float a = (float) Math.clamp((mx - x - 6) / (WIDTH - 12), 0, 1);
        if (held == 2) hue = a;
        else {
            full = a;
            light = 1 - (float) Math.clamp((my - y - 6) / FIELD, 0, 1);
        }
        typed = hex(rgb());
        to.accept(rgb());
        return true;
    }

    boolean release() {
        boolean was = held != 0;
        held = 0;
        return was;
    }

    boolean type(char c) {
        if (!open()) return false;
        if (c == '#') typed = "#";
        else if (Character.digit(c, 16) >= 0) {
            if (typed.length() > 6) typed = "#";
            typed += Character.toLowerCase(c);
            if (typed.length() == 7) {
                int rgb = Integer.parseInt(typed.substring(1), 16);
                begin.run();
                take(rgb);
                to.accept(rgb);
            }
        }
        return true;
    }

    boolean key(int code) {
        if (!open()) return false;
        if (code == GLFW.GLFW_KEY_ESCAPE || code == GLFW.GLFW_KEY_ENTER) close();
        if (code == GLFW.GLFW_KEY_BACKSPACE && typed.length() > 1) typed = typed.substring(0, typed.length() - 1);
        return true;
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (!open()) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        Ui.panel(g, x, y, x + WIDTH, y + HEIGHT);
        int w = WIDTH - 12, x0 = x + 6, y0 = y + 6;
        for (int i = 0; i < w; i += CELL)
            g.fillGradient(
                    x0 + i,
                    y0,
                    x0 + i + CELL,
                    y0 + FIELD,
                    0xFF000000 | Mth.hsvToRgb(Math.min(hue, 0.9999f), (i + CELL / 2f) / w, 1),
                    0xFF000000);
        for (int i = 0; i < w; i += 2)
            g.fill(x0 + i, strip(), x0 + i + 2, strip() + 8, 0xFF000000 | Mth.hsvToRgb((i + 1f) / w, 1, 1));
        float px = x0 + full * w, py = y0 + (1 - light) * FIELD;
        Ui.ring(g, px, py, 4, 2.4f, 0, 360, 0xFF161A28);
        Ui.ring(g, px, py, 3.6f, 1.2f, 0, 360, Ui.text());
        int at = Math.round(x0 + hue * w);
        g.fill(at - 2, strip() - 1, at + 2, strip() + 9, 0xFF161A28);
        g.fill(at - 1, strip(), at + 1, strip() + 8, Ui.text());
        int each = READY.length / ROWS;
        for (int i = 0; i < READY.length; i++) {
            int sx = x0 + i % each * (SWATCH + 1), sy = ready() + i / each * (SWATCH + 2);
            boolean hot = mx >= sx && mx < sx + SWATCH && my >= sy && my < sy + SWATCH;
            g.fill(sx, sy, sx + SWATCH, sy + SWATCH, 0xFF000000 | READY[i]);
            Ui.frame(g, sx, sy, sx + SWATCH, sy + SWATCH, hot ? Ui.text() : Ui.line());
        }
        int low = y + HEIGHT - 16;
        g.fill(x0, low, x0 + 12, low + 11, 0xFF000000 | rgb());
        Ui.frame(g, x0, low, x0 + 12, low + 11, Ui.line());
        g.drawString(font, typed, x0 + 17, low + 2, Ui.text(), false);
        String hint = I18n.get("mce.editor.color.hint");
        g.drawString(font, hint, x + WIDTH - 6 - font.width(hint), low + 2, Ui.muted(), false);
        g.pose().popPose();
    }
}
