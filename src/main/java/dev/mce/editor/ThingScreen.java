package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import dev.mce.data.model.V3;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Picks a thing for a scene (D48): from the shelf with pictures, from the hand or from the world. */
final class ThingScreen extends Screen {
    private static final int CELL = 20, TOP = 52;

    private final Screen back;
    private final BiConsumer<JsonObject, String> then;
    private final Map<ThingShelf.Tab, List<ThingShelf.Thing>> shelf = new EnumMap<>(ThingShelf.Tab.class);
    private ThingShelf.Tab tab = ThingShelf.Tab.ITEM;
    private List<ThingShelf.Thing> shown = List.of();
    private String typed = "";
    private int first; // the first row that is seen
    /** Only an id is wanted, for a line of a form; null for a thing of a scene. */
    private Consumer<String> id;

    private List<ThingShelf.Tab> tabs = List.of(
            ThingShelf.Tab.ITEM, ThingShelf.Tab.BLOCK, ThingShelf.Tab.ENTITY, ThingShelf.Tab.LIGHT);

    /** What a line of a form is about is chosen by its picture (D146). */
    static void id(List<ThingShelf.Tab> tabs, String now, Consumer<String> take) {
        Minecraft mc = Minecraft.getInstance();
        ThingScreen s = new ThingScreen(mc.screen, null);
        s.tabs = tabs;
        s.tab = now.startsWith("#") && tabs.contains(ThingShelf.Tab.GROUP) ? ThingShelf.Tab.GROUP : tabs.get(0);
        s.id = take;
        mc.setScreen(s);
    }

    /** Asks what the new thing is and puts it into the middle of the picture. */
    static void into(
            Screen back, ScenePlace place, DocTree tree, int time, Consumer<int[]> made, Consumer<String> tell) {
        Minecraft mc = Minecraft.getInstance();
        V3 at = HereKeys.ahead(mc);
        mc.setScreen(new ThingScreen(back, (prop, told) -> {
            String wrong = place.need(() -> {
                tree.history.remember(tree);
                HereKeys.emptyHand(tree.doc, prop, mc.player);
                made.accept(HereKeys.add(tree.doc, prop, time, place.frame().toLocal(at)));
            });
            tell.accept(wrong.isEmpty() ? told : wrong);
        }));
    }

    /** {@code then} gets the thing and what to tell the author about it. */
    ThingScreen(Screen back, BiConsumer<JsonObject, String> then) {
        super(Component.translatable("mce.editor.thing" + (then == null ? ".pick" : "")));
        this.back = back;
        this.then = then;
    }

    @Override
    protected void init() {
        UiField search = new UiField(font, 10, 28, width / 2 - 14, 18);
        search.setMaxLength(80);
        search.setValue(typed);
        search.setResponder(s -> {
            typed = s;
            find();
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        int w = (width / 2 - 10) / Math.max(2, tabs.size()), x = width / 2;
        for (ThingShelf.Tab t : tabs) {
            Component name = Component.translatable("mce.editor.thing." + t.id());
            addRenderableWidget(new UiButton(name, x, 28, w - 3, 18, () -> open(t)).picked(t == tab));
            x += w;
        }
        ItemStack hand = minecraft.player.getMainHandItem();
        Optional<ThingCopy.Copy> held =
                hand.isEmpty() ? Optional.empty() : Optional.of(ThingCopy.of(hand, minecraft.player));
        int third = (width - 20) / 3;
        if (tabs.contains(ThingShelf.Tab.ITEM)) copy("hand", held, 10, third - 4, Icon.GIVE);
        if (tabs.contains(ThingShelf.Tab.BLOCK))
            copy("seen", ThingCopy.seen(minecraft.player).filter(this::fits), 10 + third, third - 4, Icon.EYE);
        Component leave = Component.translatable("mce.editor.time.back");
        addRenderableWidget(new UiButton(leave, 10 + 2 * third, height - 24, third, 18, this::onClose).icon(Icon.BACK));
        find();
    }

    private void copy(String key, Optional<ThingCopy.Copy> what, int x, int w, Icon icon) {
        String name = what.map(ThingCopy.Copy::name).orElse("-");
        Component text = Component.literal(Ui.fit(
                font, Component.translatable("mce.editor.thing." + key, name).getString(), w - 20));
        UiButton b = new UiButton(text, x, height - 24, w, 18, () -> what.ifPresent(this::take)).icon(icon);
        b.active = what.isPresent();
        addRenderableWidget(b);
    }

    private boolean fits(ThingCopy.Copy c) {
        return id == null || c.prop().has(ThingShelf.Tab.BLOCK.id());
    }

    private void take(ThingCopy.Copy c) {
        done(
                c.prop(),
                c.whole()
                        ? ""
                        : Component.translatable("mce.editor.thing.too_much").getString());
    }

    private void done(JsonObject prop, String message) {
        minecraft.setScreen(back);
        if (id == null) then.accept(prop, message);
        else
            for (ThingShelf.Tab t : tabs) {
                String key = t == ThingShelf.Tab.WEAR ? ThingShelf.Tab.ITEM.id() : t.id(); // clothes are items too
                if (!prop.has(key)) continue;
                id.accept(prop.get(key).getAsString());
                return;
            }
    }

    private void open(ThingShelf.Tab t) {
        tab = t;
        first = 0;
        rebuildWidgets();
    }

    private void find() {
        shown = ThingShelf.find(shelf.computeIfAbsent(tab, ThingShelf::all), typed);
        first = 0;
    }

    // --- the grid ---

    /** Lights have no look of their own, so their names stand beside. */
    private boolean named() {
        return tab == ThingShelf.Tab.LIGHT || tab == ThingShelf.Tab.GROUP;
    }

    private int wide() {
        return named() ? (width - 28) / 2 : CELL;
    }

    private int columns() {
        return (width - 28) / wide();
    }

    private int rows() {
        return (height - 30 - TOP - 6) / CELL;
    }

    private int most() {
        return Math.max(0, (shown.size() + columns() - 1) / columns() - rows());
    }

    private ThingShelf.Thing at(double mx, double my) {
        int c = (int) Math.floor((mx - 13) / wide()), r = (int) Math.floor((my - TOP - 3) / CELL);
        if (c < 0 || c >= columns() || r < 0 || r >= rows()) return null;
        int i = (first + r) * columns() + c;
        return i < shown.size() ? shown.get(i) : null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        ThingShelf.Thing t = at(mx, my);
        if (t == null) return super.mouseClicked(mx, my, button);
        done(t.prop(), "");
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        first = Math.clamp(first - (int) Math.signum(dy) * 2, 0, most());
        return true;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if ((code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER) && !shown.isEmpty() && !typed.isBlank()) {
            done(shown.get(0).prop(), "");
            return true;
        }
        if (code == GLFW.GLFW_KEY_ENTER && id != null && typed.contains(":")) { // of a mod that is not here
            minecraft.setScreen(back);
            id.accept(typed.strip());
            return true;
        }
        return super.keyPressed(code, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawString(font, title, 10, 12, Ui.gold());
        String count = String.valueOf(shown.size());
        g.drawString(font, count, width - 10 - font.width(count), 12, Ui.muted());
        if (typed.isEmpty())
            g.drawString(font, Component.translatable("mce.editor.thing.search"), 19, 33, Ui.muted(), false);
        int bottom = TOP + rows() * CELL + 6;
        Ui.panel(g, 10, TOP, width - 10, bottom);
        ThingShelf.Thing hot = at(mx, my);
        for (int i = first * columns(); i < Math.min(shown.size(), (first + rows()) * columns()); i++) {
            ThingShelf.Thing t = shown.get(i);
            int x = 13 + i % columns() * wide(), y = TOP + 3 + (i / columns() - first) * CELL;
            if (t == hot) g.fill(x, y, x + wide(), y + CELL, Ui.picked());
            if (t.icon().isEmpty()) Icon.WORLD.draw(g, x + CELL / 2f, y + CELL / 2f, 12, 0, Ui.soft(), false);
            else g.renderItem(t.icon(), x + 2, y + 2);
            if (named()) g.drawString(font, Ui.fit(font, t.name(), wide() - 26), x + 23, y + 6, Ui.text(), false);
        }
        if (shown.isEmpty())
            Ui.centered(
                    g,
                    font,
                    Component.translatable("mce.editor.thing.none").getString(),
                    width / 2f,
                    TOP + 20,
                    Ui.muted());
        if (most() > 0) {
            int h = bottom - TOP - 4, bar = Math.max(8, h * rows() / (rows() + most()));
            int y = TOP + 2 + (h - bar) * first / most();
            g.fill(width - 13, y, width - 11, y + bar, Ui.gold());
        }
        if (hot != null && !named())
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(hot.name()),
                            Component.literal(hot.id()).withColor(Ui.muted() & 0xFFFFFF),
                            Component.literal(hot.mod()).withColor(Ui.blue() & 0xFFFFFF)),
                    mx,
                    my);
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
