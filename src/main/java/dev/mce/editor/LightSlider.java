package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** One number of a lamp; the wheel goes by one step, the right button back to the usual. */
final class LightSlider extends AbstractSliderButton {
    final String what;
    private final JsonObject lamp;
    private final double low, most, step, usual;
    private final Runnable changed;

    LightSlider(int x, int y, int w, int h, JsonObject lamp, String what, double low, double most, double step, double usual, Runnable changed) {
        super(x, y, w, h, Component.empty(), 0);
        this.lamp = lamp;
        this.what = what;
        this.low = low;
        this.most = most;
        this.step = step;
        this.usual = usual;
        this.changed = changed;
        value = (now() - low) / (most - low);
        updateMessage();
    }

    private double now() {
        return lamp.has(what) ? lamp.get(what).getAsDouble() : usual;
    }

    @Override
    protected void updateMessage() {
        String s = I18n.get("mce.editor.light." + what), n = FormValues.number(now());
        setMessage(Component.literal(what.equals("cone") && now() == 0 ? s + ": " + I18n.get("mce.editor.light.round") : s + ": " + n));
    }

    @Override
    protected void applyValue() {
        put(low + value * (most - low));
    }

    private void put(double to) {
        double is = Math.round(Math.round(Math.clamp(to, low, most) / step) * step * 100) / 100.0;
        if (is == usual || what.equals("cone") && is < 5) lamp.remove(what);
        else lamp.addProperty(what, is);
        value = (now() - low) / (most - low);
        updateMessage();
        changed.run();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 1 || !isMouseOver(mx, my)) return super.mouseClicked(mx, my, button);
        put(usual);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        put(now() + Math.signum(dy) * step);
        return true;
    }

    @Override
    public void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        int x0 = getX(), y0 = getY(), x1 = x0 + width, y1 = y0 + height, gold = Ui.gold() & 0xFFFFFF;
        Ui.inset(g, x0, y0, x1, y1);
        int at = x0 + (int) Math.round(value * (width - 5));
        g.fill(x0 + 1, y0 + 1, at + 1, y1 - 1, 0x38000000 | gold);
        g.fill(at + 1, y0 + 1, at + 4, y1 - 1, (isHoveredOrFocused() ? 0xFF000000 : 0xD0000000) | gold);
        g.drawString(Minecraft.getInstance().font, getMessage(), x0 + 5, y0 + 3, Ui.text(), false);
    }
}
