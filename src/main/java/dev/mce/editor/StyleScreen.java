package dev.mce.editor;

import dev.mce.MceServices;
import dev.mce.client.look.Styles;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.core.Look;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** All styles of the game part side by side, to take one of them (D92). */
final class StyleScreen extends Screen {
    private static final int TOP = 26, GAP = 8, NAME = 18, COLUMNS = 3;

    private final Screen back;
    private final Styles styles;
    private final List<String> all;
    private final Consumer<String> take;
    private String picked;
    private int first;

    /** @param now the one that is on, or nothing */
    StyleScreen(Screen back, Styles styles, String now, Consumer<String> take) {
        super(Component.translatable("mce.editor.style.title"));
        this.back = back;
        this.styles = styles;
        this.take = take;
        all = styles.all();
        picked = now;
    }

    static String name(String id) {
        return I18n.exists("mce.style." + id) ? I18n.get("mce.style." + id) : id;
    }

    /** From a field of a document. */
    static void ask(String now, Consumer<String> take) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new StyleScreen(mc.screen, EditorKnown.looks().styles, now, take));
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

    private int high() {
        return Math.min(150, (height - TOP - 32 - GAP) / 2);
    }

    /** Which one is there, or -1. */
    private int at(double mx, double my) {
        int w = wide() + GAP, h = high() + GAP;
        int x = (int) Math.floor((mx - 8) / w), y = (int) Math.floor((my - TOP) / h);
        if (x < 0 || x >= COLUMNS || y < 0 || y > 1 || mx - 8 - x * w > wide() || my - TOP - y * h > high()) return -1;
        int i = first + y * COLUMNS + x;
        return i < all.size() ? i : -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Deco.title(g, font, title.getString(), 10, 9);
        int over = at(mx, my);
        Look was = MceServices.look();
        for (int i = first; i < Math.min(all.size(), first + 2 * COLUMNS); i++) {
            int k = i - first, x = 8 + k % COLUMNS * (wide() + GAP), y = TOP + k / COLUMNS * (high() + GAP);
            String id = all.get(i);
            boolean on = id.equals(picked);
            Ui.panel(g, x, y, x + wide(), y + high());
            if (on || i == over) Ui.frame(g, x, y, x + wide(), y + high(), on ? Ui.gold() : Ui.soft());
            Ui.centered(
                    g,
                    font,
                    name(id),
                    x + wide() / 2f,
                    y + high() - 13,
                    on ? Ui.gold() : i == over ? Ui.text() : Ui.soft());
            MceServices.get().wear(was.with(styles.get(id)));
            try {
                sample(g, x + 5, y + 5, x + wide() - 5, y + high() - NAME);
            } finally {
                MceServices.get().wear(was);
            }
        }
        if (all.size() > 2 * COLUMNS)
            g.drawString(font, I18n.get("mce.editor.style.more"), 10, height - 19, Ui.muted());
        for (var r : renderables) r.render(g, mx, my, partial);
    }

    /** A talk in small: a name, words, a price, answers and a key. */
    private void sample(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Game.panel(g, x0, y0, x1, y1);
        int x = x0 + 14, y = y0 + 13, right = x1 - 14;
        Game.portrait(g, x, y, 24, 1);
        g.renderItem(new ItemStack(Items.BREAD), x + 4, y + 4);
        Game.plate(g, font, I18n.get("mce.editor.style.who"), x + 31, y - 1, Game.gold(), 1);
        Game.words(
                g, font, Ui.fit(font, I18n.get("mce.editor.style.words"), right - x - 31), x + 31, y + 17, Game.text());
        int by = y + 32, half = (right - x - 6) / 2;
        for (int i = 0; i < 2; i++) {
            int bx = x + i * (half + 6);
            GameButton.face(g, bx, by, bx + half, by + 18, true, i == 0, false);
            String s = Ui.fit(font, I18n.get("mce.editor.style.answer" + (i + 1)), half - 8);
            Game.centered(g, font, s, bx + half / 2f, by + 5, GameButton.words(true, i == 0));
        }
        if (by + 48 > y1) return;
        Game.bar(g, x, x + half, by + 28, 0.6f, Game.gold(), 1);
        Keys.row(
                g,
                font,
                x + half + 6 + half / 2,
                by + 31,
                1,
                List.of(new Keys.Does(minecraft.options.keyUse, I18n.get("mce.editor.style.key"))));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        picked = all.get(i);
        onClose();
        take.accept(picked);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int rows = (all.size() + COLUMNS - 1) / COLUMNS;
        first = Math.clamp(first / COLUMNS - (int) Math.signum(dy), 0, Math.max(0, rows - 2)) * COLUMNS;
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }
}
