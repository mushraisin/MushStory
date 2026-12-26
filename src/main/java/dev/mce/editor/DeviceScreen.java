package dev.mce.editor;

import dev.mce.client.play.FarLook;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** All radios, phones or mirrors side by side, to take one of them; also those of resource packs (D105). */
final class DeviceScreen extends Screen {
    private static final int TOP = 26, GAP = 8, COLUMNS = 3;

    private final Screen back;
    private final List<FarLook> all;
    private final String now;
    private final Consumer<String> take;

    private DeviceScreen(Screen back, String by, String now, Consumer<String> take) {
        super(Component.translatable("mce.editor.device." + by));
        this.back = back;
        this.now = now;
        this.take = take;
        all = FarLook.all(by);
    }

    static void ask(String by, String now, Consumer<String> take) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new DeviceScreen(mc.screen, by, now, take));
    }

    static String name(String id) {
        String key = "mce.editor.device.look." + id;
        return I18n.exists(key) ? I18n.get(key) : id;
    }

    @Override
    protected void init() {
        addRenderableWidget(
                new UiButton(Component.translatable("gui.back"), width - 98, height - 24, 90, 18, this::onClose)
                        .icon(Icon.BACK));
    }

    private int wide() {
        return (width - 16 - (COLUMNS - 1) * GAP) / COLUMNS;
    }

    /** As many rows as there are, all in the window. */
    private int high() {
        int rows = Math.max(1, (all.size() + COLUMNS - 1) / COLUMNS);
        return Math.min(270, (height - TOP - 32) / rows - GAP);
    }

    private int at(double mx, double my) {
        int w = wide() + GAP, h = high() + GAP;
        int x = (int) Math.floor((mx - 8) / w), y = (int) Math.floor((my - TOP) / h);
        if (x < 0 || x >= COLUMNS || y < 0 || mx - 8 - x * w > wide() || my - TOP - y * h > high()) return -1;
        int i = y * COLUMNS + x;
        return i < all.size() ? i : -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Deco.title(g, font, title.getString(), 10, 9);
        int over = at(mx, my);
        for (int i = 0; i < all.size(); i++) {
            FarLook look = all.get(i);
            int x = 8 + i % COLUMNS * (wide() + GAP), y = TOP + i / COLUMNS * (high() + GAP);
            boolean on = look.name.equals(now);
            Ui.panel(g, x, y, x + wide(), y + high());
            if (on || i == over) Ui.frame(g, x, y, x + wide(), y + high(), on ? Ui.gold() : Ui.soft());
            float k = Math.min(1, Math.min((wide() - 16f) / look.w, (high() - 28f) / look.h));
            g.pose().pushPose();
            g.pose().translate(x + (wide() - look.w * k) / 2, y + 6 + (high() - 26 - look.h * k) / 2, 0);
            g.pose().scale(k, k, 1);
            look.draw(g, 0, 0);
            g.pose().popPose();
            int color = on ? Ui.gold() : i == over ? Ui.text() : Ui.soft();
            Ui.centered(g, font, name(look.name), x + wide() / 2f, y + high() - 13, color);
        }
        for (var r : renderables) r.render(g, mx, my, partial);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int i = at(mx, my);
        if (i < 0) return false;
        take.accept(all.get(i).name);
        onClose();
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
