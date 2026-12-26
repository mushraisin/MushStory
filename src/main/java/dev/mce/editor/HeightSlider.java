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

/** How tall a character is, in blocks; a model of its own is made larger or smaller instead (D218). */
final class HeightSlider extends AbstractSliderButton {
    private static final double STEP = 0.05, SMALLEST = 0.25, LARGEST = 4;
    private static final int HANDLE = 6;

    private final JsonObject model;
    private final boolean person;

    HeightSlider(int x, int y, int w, int h, JsonObject model, boolean person) {
        super(x, y, w, h, Component.empty(), 0);
        this.model = model;
        this.person = person;
        value = (now() - low()) / (high() - low());
        updateMessage();
    }

    private String field() {
        return person ? "height" : "scale";
    }

    private double usual() {
        return person ? NpcDef.TALL : 1;
    }

    private double low() {
        return person ? NpcDef.LOWEST : SMALLEST;
    }

    private double high() {
        return person ? NpcDef.HIGHEST : LARGEST;
    }

    private double now() {
        return model.has(field()) ? model.get(field()).getAsDouble() : usual();
    }

    @Override
    protected void updateMessage() {
        String much = String.format(Locale.getDefault(), "%.2f", now());
        setMessage(Component.literal(I18n.get(person ? "mce.person.height" : "mce.person.scale", much)));
    }

    @Override
    protected void applyValue() {
        put(Math.round((low() + value * (high() - low())) / STEP) * STEP);
    }

    private void put(double size) {
        double is = Math.round(Math.clamp(size, low(), high()) * 100) / 100.0;
        if (is == usual()) model.remove(field());
        else model.addProperty(field(), is);
        value = (is - low()) / (high() - low());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 1 || !isMouseOver(mx, my)) return super.mouseClicked(mx, my, button);
        put(usual()); // the right button: as it was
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
        g.drawString(Minecraft.getInstance().font, getMessage(), x0, y0 - 12, Ui.soft()); // over it, like the other headings
    }
}
