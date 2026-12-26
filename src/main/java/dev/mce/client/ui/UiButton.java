package dev.mce.client.ui;

import dev.mce.MceServices;
import dev.mce.core.Look;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** A button in the look of MCE; {@link #picked} marks the open tab, {@link #primary} the main action. */
public class UiButton extends Button {
    private boolean picked;
    private boolean primary;
    private Icon icon;
    /** How much it shines, it does not jump. */
    private float glow;

    public UiButton(Component text, int x, int y, int width, int height, Runnable does) {
        super(x, y, width, height, text, b -> does.run(), DEFAULT_NARRATION);
    }

    public UiButton picked(boolean picked) {
        this.picked = picked;
        return this;
    }

    /** A picture before the words, when there is room for both. */
    public UiButton icon(Icon icon) {
        this.icon = icon;
        return this;
    }

    public UiButton primary() {
        primary = true;
        return this;
    }

    /** Everything of a button but the words. */
    public static void face(
            GuiGraphics g,
            int x0,
            int y0,
            int x1,
            int y1,
            boolean active,
            boolean lit,
            boolean picked,
            boolean primary,
            float glow) {
        String piece = !active ? "button_off" : picked || primary ? "button_picked" : lit ? "button_hover" : "button";
        if (Slices.draw(g, piece, x0, y0, x1, y1, 1)) return;
        if (Slices.draw(g, "button", x0, y0, x1, y1, active ? 1 : 0.5f)) {
            if (lit) g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, Ui.HOVER);
            return;
        }
        int high = Ui.tone(Look.Tone.BUTTON), low = Ui.tone(Look.Tone.BUTTON_LOW);
        g.fillGradient(x0 + 1, y0 + 1, x1 - 1, y1 - 1, lit ? Ui.mix(high, -1, 0.07f) : high, lit ? high : low);
        g.fill(x0 + 1, y1, x1 - 1, y1 + 1, 0x50000000);
        g.fill(x0 + 2, y0 + 1, x1 - 2, y0 + 2, active ? 0x26FFFFFF : 0x10FFFFFF); // light from above
        int gold = Ui.gold(), line = Ui.line();
        g.fillGradient(x0 + 1, (y0 + y1) / 2, x1 - 1, y1 - 1, 0, Ui.fade(gold, primary ? 0.2f : 0.16f * glow));
        Ui.frame(g, x0, y0, x1, y1, Ui.mix(primary && active ? Ui.mix(line, gold, 0.4f) : line, gold, glow));
        if ((picked || primary) && MceServices.look().ornaments())
            Deco.divide(g, (x0 + x1) / 2, y1 - 1, (x1 - x0) / 2 - 2, gold, active ? 1 : 0.3f);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int x0 = getX(), y0 = getY(), x1 = x0 + width, y1 = y0 + height;
        boolean lit = active && isHoveredOrFocused();
        glow = Mth.clamp(glow + (lit || picked ? 0.15f : -0.1f), 0, 1);
        face(g, x0, y0, x1, y1, active, lit, picked, primary, glow);
        Font font = Minecraft.getInstance().font;
        int color = !active ? Ui.off() : picked || primary ? Ui.gold() : lit ? Ui.text() : Ui.soft();
        String all = getMessage().getString();
        if (icon != null && Ui.ink(font, all) > width - 8) { // the picture alone, the words when pointed at
            icon.draw(g, x0 + width / 2f, y0 + height / 2f, Icon.SIZE, 0, color, false);
            if (getTooltip() == null) setTooltip(net.minecraft.client.gui.components.Tooltip.create(getMessage()));
            return;
        }
        setTooltip(null);
        String label = Ui.fit(font, all, width - 6);
        int lead = icon != null && Ui.ink(font, label) + Icon.SIZE + 3 <= width - 8 ? Icon.SIZE + 3 : 0; // room at both ends
        float x = Projection.snap(x0 + (width - Ui.ink(font, label) - lead) / 2f);
        float y = Projection.snap(y0 + (height - Ui.INK) / 2f);
        if (lead > 0) icon.draw(g, x + Icon.SIZE / 2f, y + Ui.INK / 2f, Icon.SIZE, 0, color, false);
        g.drawString(font, label, x + lead, y, color, false);
    }
}
