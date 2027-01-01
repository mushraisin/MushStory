package dev.mce.editor;

import dev.mce.client.ui.Ui;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Hides the panels of an editor (D46): H leaves only the picture with its handles, so the whole screen is
 * there to work in; once more leaves the picture alone, as the player will see it; and then all is back.
 */
final class Veil {
    /** A window whose panels can be hidden. */
    interface Of {
        Veil veil();
    }

    private static final int ALL = 0, HANDLES = 1, NOTHING = 2;
    private static final String KEY = "H";
    private static final float SHOWN = 2500; // how long the hint stays, in milliseconds

    private int state;
    private long since;
    private int x0, x1, y;

    /** The panels are there. */
    boolean open() {
        return state == ALL;
    }

    /** The handles on the picture are there. */
    boolean handles() {
        return state != NOTHING;
    }

    private void next() {
        state = (state + 1) % 3;
        since = Util.getMillis();
    }

    boolean key(int code, int mods) {
        if (code != GLFW.GLFW_KEY_H || (mods & GLFW.GLFW_MOD_CONTROL) != 0) return false;
        next();
        return true;
    }

    /** With nothing on the screen Esc brings the panels back and does not leave. */
    boolean back(int code) {
        if (code != GLFW.GLFW_KEY_ESCAPE || state == ALL) return false;
        state = ALL;
        return true;
    }

    boolean click(double mx, double my) {
        if (state != ALL || mx < x0 || mx >= x1 || my < y - 3 || my >= y + 12) return false;
        next();
        return true;
    }

    /** Before the buttons are drawn. */
    void apply(Screen s) {
        s.children().forEach(c -> {
            if (c instanceof AbstractWidget w) w.visible = open();
        });
    }

    /** The mark left of the one for help, {@code over} a picture; with the panels hidden only a hint that goes away. */
    void render(GuiGraphics g, Font font, int width, int y, boolean over, double mx, double my) {
        render(g, font, width, y, over, false, mx, my);
    }

    /** @param brief only the key is shown while the panels are there */
    void render(GuiGraphics g, Font font, int width, int y, boolean over, boolean brief, double mx, double my) {
        this.y = y;
        Component what = Component.translatable("mce.editor.veil." + state);
        int cap = Ui.capWidth(font, KEY), w = cap + 4 + font.width(what);
        if (state == ALL && brief) {
            x1 = width - Ui.capWidth(font, "F1") - 34; // the bin stands between them
            x0 = x1 - cap;
            boolean hot = mx >= x0 && mx < x1 && my >= y - 3 && my < y + 12;
            Ui.chip(g, font, KEY, x0, y, hot ? Ui.text() : Ui.gold(), 1);
            if (hot) StageScreen.told(g, font, what.getString(), x1 - font.width(what) - 10, y + 14);
            return;
        }
        if (state == ALL) {
            x1 = width - Help.room(font) - 22;
            x0 = x1 - w;
            if (over) g.fill(x0 - 4, y - 5, x1 + 4, y + 13, Ui.deep(0xB0));
            boolean hot = mx >= x0 && mx < x1 && my >= y - 3 && my < y + 12;
            Ui.chip(g, font, KEY, x0, y, hot ? Ui.text() : Ui.gold(), 1);
            g.drawString(font, what, x0 + cap + 4, y, hot ? Ui.text() : Ui.soft());
            return;
        }
        float left = Math.min(1, (SHOWN - (Util.getMillis() - since)) / 500);
        if (left <= 0.05f) return;
        int x = (width - w) / 2;
        Ui.panel(g, x - 6, 5, x + w + 6, 22, left);
        Ui.chip(g, font, KEY, x, 10, Ui.gold(), left);
        g.drawString(font, what, x + cap + 4, 10, Ui.text(Ui.text(), left));
    }

    /** Only the key. */
    static int room(Font font, boolean brief) {
        return brief ? Ui.capWidth(font, KEY) + 12 : room(font);
    }

    /** The room the mark takes, from the right edge on. */
    static int room(Font font) {
        return Ui.capWidth(font, KEY) + 4 + font.width(Component.translatable("mce.editor.veil.0")) + 12;
    }
}
