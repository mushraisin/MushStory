package dev.mce.client.ui;

import dev.mce.MceServices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** A button of the windows a player sees (D92); the editor has {@link UiButton}. */
public class GameButton extends Button {
    private boolean picked, primary, tab;
    private Sign sign;

    public GameButton(Component text, int x, int y, int width, int height, Runnable does) {
        super(x, y, width, height, text, b -> does.run(), DEFAULT_NARRATION);
    }

    public GameButton picked(boolean picked) {
        this.picked = picked;
        return this;
    }

    public GameButton primary() {
        primary = true;
        return this;
    }

    /** A bookmark; the open one is {@link #picked}. */
    public GameButton tab() {
        tab = true;
        return this;
    }

    public GameButton sign(Sign sign) {
        this.sign = sign;
        return this;
    }

    /** The colour of the words on it. */
    public static int words(boolean active, boolean lit) {
        if (!active) return Game.off();
        return !lit ? Game.text() : MceServices.look().style().shadow() ? -1 : Game.gold();
    }

    /** Everything of a button but the words. */
    public static void face(
            GuiGraphics g, int x0, int y0, int x1, int y1, boolean active, boolean lit, boolean picked) {
        String piece = !active ? "button_off" : picked ? "button_picked" : lit ? "button_hover" : "button";
        if (Slices.draw(g, piece, x0, y0, x1, y1, 1)) return;
        if (Slices.draw(g, "button", x0, y0, x1, y1, active ? 1 : 0.5f)) {
            if (lit) g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, Ui.HOVER);
            return;
        }
        Game.part(
                g,
                !active ? "button_off" : lit ? "button_lit" : picked ? "button_picked" : "button",
                x0,
                y0,
                x1,
                y1,
                1);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        int x0 = getX(), y0 = getY(), x1 = x0 + width, y1 = y0 + height;
        boolean lit = active && isHoveredOrFocused();
        String mark = picked ? "tab_open" : lit ? "tab_lit" : "tab";
        boolean leather = tab && Game.part(g, mark, x0, y0, x1, y1, 1);
        if (!leather) face(g, x0, y0, x1, y1, active, lit, picked || primary);
        Font font = Minecraft.getInstance().font;
        int color = words(active, lit || picked || primary);
        if (leather && !picked) color = lit ? -1 : 0xFFF1DDB8;
        int lead = sign == null ? 0 : Sign.SIZE + 3, room = width - 18 - lead;
        String label = Ui.fit(font, getMessage().getString(), room);
        // whole dots, or the letters would lie between those of the wood; the lower edge is thicker by one
        int x = x0 + (width - Ui.ink(font, label) - lead) / 2, y = y0 + (height - Ui.INK - 1) / 2;
        if (sign != null) sign.draw(g, x, y - 1, active ? 1 : 0.5f);
        if (leather) g.drawString(font, label, x + lead, y, color, !picked);
        else Game.words(g, font, label, x + lead, y, color);
    }
}
