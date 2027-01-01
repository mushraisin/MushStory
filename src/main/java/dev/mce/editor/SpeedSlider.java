package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.NpcDef;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** How fast a character walks: a multiplier of the usual speed of its steps (D224). */
final class SpeedSlider extends AbstractSliderButton {
    private static final double STEP = 0.05;
    private static final int HANDLE = 6;

    private final JsonObject doc;

    SpeedSlider(int x, int y, int w, int h, JsonObject doc) {
        super(x, y, w, h, Component.empty(), 0);
        this.doc = doc;
        value = (now() - low()) / (high() - low());
        updateMessage();
    }

    private double low() {
        return NpcDef.LOWEST_SPEED;
    }

    private double high() {
        return NpcDef.HIGHEST_SPEED;
    }

    private double now() {
        return doc.has("speed") ? doc.get("speed").getAsDouble() : NpcDef.USUAL_SPEED;
    }

    @Override
    protected void updateMessage() {
        String much = String.format(Locale.getDefault(), "%.2f", now());
        setMessage(Component.literal(I18n.get("mce.person.speed", much)));
    }

    @Override
    protected void applyValue() {
        put(Math.round((low() + value * (high() - low())) / STEP) * STEP);
    }

    private void put(double speed) {
        double is = Math.round(Math.clamp(speed, low(), high()) * 100) / 100.0;
        if (is == NpcDef.USUAL_SPEED) doc.remove("speed");
        else doc.addProperty("speed", is);
        value = (is - low()) / (high() - low());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 1 || !isMouseOver(mx, my)) return super.mouseClicked(mx, my, button);
        put(NpcDef.USUAL_SPEED); // the right button: as it was
        updateMessage();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        put(now() + Math.signum(dy) * STEP);
        updateMessage();
        return true;
    }

    @Override
    public void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        int x0 = getX(), y0 = getY(), x1 = x0 + width, y1 = y0 + height;
        Ui.inset(g, x0, y0, x1, y1);
        int at = x0 + (int) Math.round(value * (width - HANDLE));
        int gold = Ui.gold() & 0xFFFFFF;
        g.fill(x0 + 1, y0 + 1, at + 1, y1 - 1, 0x38000000 | gold);
        g.fill(at + 1, y0 + 1, at + HANDLE - 1, y1 - 1, (isHoveredOrFocused() ? 0xFF000000 : 0xD0000000) | gold);
        g.drawString(
                Minecraft.getInstance().font, getMessage(), x0, y0 - 12, Ui.soft()); // over it, like the other headings
    }
}
