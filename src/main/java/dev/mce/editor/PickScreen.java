package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiCard;
import dev.mce.client.ui.UiField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** One of many things is chosen: cards in groups, and a field to find one by its name. */
final class PickScreen extends Screen implements TopBar.On {
    private record One(Icon icon, String name, String about, String value) {}

    private final Screen back;
    private final Map<String, List<One>> groups = new LinkedHashMap<>();
    private final CardList list = new CardList();
    private Consumer<String> then = s -> {};
    private String button = "", wanted = "";
    private Icon icon = Icon.PLUS;
    private Runnable does;
    private TopBar bar;

    /** @param title a translation key */
    PickScreen(Screen back, String title) {
        super(Component.translatable(title));
        this.back = back;
    }

    void add(String group, Icon icon, String name, String about, String value) {
        groups.computeIfAbsent(group, k -> new ArrayList<>()).add(new One(icon, name, about, value));
    }

    /** Something else that can be done here, at the top. */
    void does(String key, Icon icon, Runnable does) {
        button = key;
        this.icon = icon;
        this.does = does;
    }

    void then(Consumer<String> then) {
        this.then = then;
    }

    @Override
    protected void init() {
        bar = new TopBar(this, 0, this::addRenderableWidget).back(this::onClose);
        if (does != null) bar.add(button, icon, does);
        UiField find = new UiField(font, width / 2 - 80, 24, 160, 16);
        find.setHint(Component.translatable("mce.editor.home.find").withStyle(ChatFormatting.DARK_GRAY));
        find.setValue(wanted);
        find.setResponder(v -> {
            if (v.equals(wanted)) return;
            wanted = v;
            list.first();
            place();
        });
        addRenderableWidget(find);
        setInitialFocus(find);
        place();
    }

    private void place() {
        list.cards.forEach(this::removeWidget);
        int side = Math.max(12, (width - 700) / 2);
        list.begin(side, 48, width - side, height - 8);
        String find = wanted.strip().toLowerCase(Locale.ROOT);
        groups.forEach((group, all) -> {
            for (One o : all)
                if (o.name.toLowerCase(Locale.ROOT).contains(find) || o.value.contains(find))
                    list.add(new UiCard(o.icon, Component.literal(o.name), "", 0, 0, list.wide, CardList.SMALL, () -> {
                        minecraft.setScreen(back);
                        then.accept(o.value);
                    }));
            list.head(I18n.get(group));
        });
        list.show(this::addWidget, I18n.get("mce.editor.home.nothing"));
    }

    /** Enter takes the first one that was found. */
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean enter = key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER;
        if (!enter || wanted.isBlank() || list.cards.isEmpty()) return super.keyPressed(key, scan, mods);
        list.cards.get(0).onPress();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        list.scroll(-dy * 24, true);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.backdrop(g, width, height);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        bar.render(g, null, title.getString(), false);
        list.render(g, font, mx, my, partial);
        for (var w : renderables) w.render(g, mx, my, partial);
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
