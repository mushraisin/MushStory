package dev.mce.editor;

import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * Pictures, words and sounds of every mechanic, each of which can be another one (D197). On the left the mechanics, in the
 * middle what belongs to one of them, on the right what can be done with it.
 */
abstract class ThemeScreen extends Screen implements Side.On, TopBar.On {
    static final int TOP = 44, RIGHT = 156, ROW = 14, FOOT = 28;
    /** Something was changed that is only seen after everything is read again. */
    private static boolean stale;

    final Screen back;
    /** Name of a group, and what belongs to it. */
    final Map<String, List<String>> groups = new LinkedHashMap<>();

    String group = "", picked = "", message = "";
    private int scrolled;
    private static EditorSession session;
    private TopBar bar;

    ThemeScreen(Screen back) {
        super(Component.translatable("mce.editor.theme.title"));
        this.back = back;
    }

    static void open(Screen back, EditorSession in) {
        session = in;
        net.minecraft.client.Minecraft.getInstance().setScreen(new ThemePictures(back));
    }

    static void stale() {
        stale = true;
    }

    @Override
    protected void init() {
        bar = new TopBar(this, left(), this::addRenderableWidget).back(this::onClose);
        int x = left() + 6;
        x = tab(x, "pictures", Icon.SKY, this instanceof ThemePictures, () -> new ThemePictures(back));
        x = tab(x, "colors", Icon.STAR, this instanceof ThemeColors, () -> new ThemeColors(back));
        x = tab(x, "words", Icon.TEXT, this instanceof ThemeWords, () -> new ThemeWords(back));
        tab(x, "sounds", Icon.SOUND, this instanceof ThemeSounds, () -> new ThemeSounds(back));
        UiButton scenes = new UiButton(
                        Component.translatable(Arrange.on ? "mce.editor.arrange.on" : "mce.editor.arrange.off"),
                        width - 184,
                        height - 23,
                        176,
                        18,
                        () -> {
                            Arrange.on = !Arrange.on;
                            rebuildWidgets();
                        })
                .icon(Icon.CAMERA)
                .picked(Arrange.on);
        scenes.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("mce.editor.arrange.tip")));
        addRenderableWidget(scenes);
        if (group.isEmpty() && !groups.isEmpty()) group = groups.keySet().iterator().next();
        side(width - RIGHT, TOP + 6, RIGHT - 24);
    }

    private int tab(int x, String id, Icon icon, boolean on, java.util.function.Supplier<Screen> to) {
        String words = I18n.get("mce.editor.theme." + id);
        int w = font.width(words) + 28;
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme." + id), x, 22, w, 18, () -> {
                    if (!on) minecraft.setScreen(to.get());
                })
                .icon(icon)
                .picked(on));
        return x + w + 4;
    }

    private int left() {
        return session.side.left(width);
    }

    /** Where the list of groups ends. */
    final int edge() {
        return left() + 124;
    }

    @Override
    public void go(Runnable then) {
        if (stale) minecraft.reloadResourcePacks();
        stale = false;
        then.run();
    }

    @Override
    public String here() {
        return "theme";
    }

    /** Buttons for what is picked. */
    abstract void side(int x, int y, int w);

    /** What belongs to the group. */
    abstract void middle(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my);

    abstract void beside(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my);

    /** Whether the author has made it otherwise. */
    abstract boolean own(String what);

    static String name(String group) {
        String key = "mce.editor.theme.group." + group.replace('/', '.');
        return I18n.exists(key) ? I18n.get(key) : group;
    }

    /** Groups with a name first, in the order of the alphabet. */
    static List<String> sorted(java.util.Collection<String> all) {
        List<String> out = new ArrayList<>(all);
        out.sort(java.util.Comparator.comparing((String s) -> name(s).equals(s))
                .thenComparing(ThemeScreen::name, java.text.Collator.getInstance()));
        return out;
    }

    void pick(String what) {
        picked = what;
        message = "";
        rebuildWidgets();
    }

    /** Called for another group. */
    void turned() {}

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.backdrop(g, width, height);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        bar.render(g, Icon.SKY, title.getString(), false);
        int foot = height - FOOT;
        Ui.panel(g, left() + 6, TOP, edge(), foot);
        Ui.panel(g, edge() + 4, TOP, width - RIGHT - 4, foot);
        Ui.panel(g, width - RIGHT, TOP, width - 8, foot);
        g.enableScissor(left() + 7, TOP + 2, edge() - 1, foot - 2);
        int i = 0;
        for (var e : groups.entrySet()) {
            int y = TOP + 5 + i++ * ROW - scrolled;
            boolean on = e.getKey().equals(group), over = i - 1 == at(mx, my);
            if (on) g.fill(left() + 8, y - 2, edge() - 2, y + ROW - 3, Ui.picked());
            else if (over) g.fill(left() + 8, y - 2, edge() - 2, y + ROW - 3, Ui.HOVER);
            boolean own = e.getValue().stream().anyMatch(this::own);
            if (own) Deco.diamond(g, left() + 13, y + 4, 2.5f, Ui.gold());
            g.drawString(font, Ui.fit(font, name(e.getKey()), edge() - left() - 26), left() + 19, y, on ? Ui.gold() : Ui.text());
        }
        g.disableScissor();
        middle(g, edge() + 6, TOP + 3, width - RIGHT - 6, foot - 3, mx, my);
        beside(g, width - RIGHT + 8, TOP + 6, width - 16, foot - 6, mx, my);
        for (var r : renderables) r.render(g, mx, my, partial);
        String told = message.isEmpty() ? I18n.get("mce.editor.theme.hint") : message;
        g.drawString(font, Ui.fit(font, told, width - left() - 200), left() + 8, height - 18, message.startsWith("!") ? Ui.red() : Ui.soft());
    }

    private int at(double mx, double my) {
        if (mx < left() + 6 || mx >= edge() || my < TOP + 3 || my >= height - FOOT) return -1;
        int i = (int) Math.floor((my - TOP - 3 + scrolled) / ROW);
        return i < groups.size() ? i : -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        group = List.copyOf(groups.keySet()).get(i);
        picked = "";
        message = "";
        turned();
        rebuildWidgets();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx >= edge()) return false;
        scrolled = Math.clamp(scrolled - (int) (dy * ROW * 2), 0, Math.max(0, groups.size() * ROW - (height - FOOT - TOP - 10)));
        return true;
    }

    @Override
    public void onClose() {
        go(() -> minecraft.setScreen(back));
    }
}
