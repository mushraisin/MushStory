package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.MenusEvent;
import dev.mce.client.menu.MenuDef;
import dev.mce.client.menu.MenuPart;
import dev.mce.client.menu.Menus;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * The main menu is made here (D71): it stands on the screen as the player will see it, things are moved with the
 * mouse, a small panel beside the picked one has its words and what it does.
 */
final class MenuEditor extends Screen {
    final Menus menus;
    private final Screen back;
    final MenuBoard board;
    final Choice choice = new Choice();
    final ColorBox color = new ColorBox();
    private final MenuPanel panel = new MenuPanel(this);
    String message = "";
    private String saved;
    private boolean bare;
    private boolean warned;

    /** @param back null for the main menu itself */
    MenuEditor(Screen back) {
        super(Component.translatable("mce.editor.menu.title"));
        this.back = back;
        menus = NeoForge.EVENT_BUS.post(new MenusEvent()).menus();
        JsonObject doc = menus.doc();
        saved = doc.toString();
        board = new MenuBoard(doc.has("parts") ? doc : MenuDef.first());
    }

    /** The button in the story browser. */
    static UiButton entry(Screen from, int x, int y) {
        Component name = Component.translatable("mce.editor.menu");
        return new UiButton(name, x, y, 66, 18, () -> from.getMinecraft().setScreen(new MenuEditor(from)))
                .icon(Icon.STAR);
    }

    @Override
    protected void init() {
        if (bare) return;
        int x = 6, w = Math.min(84, (width - 12) / 8 - 3);
        x = button(x, w, "mce.editor.menu.button", Icon.PLUS, () -> add(MenuPart.BUTTON, 120, 20));
        x = button(x, w, "mce.editor.menu.text", Icon.PLUS, () -> add(MenuPart.TEXT, 100, 20));
        x = button(x, w, "mce.editor.menu.picture", Icon.PLUS, this::addPicture);
        x = button(x, w, "mce.editor.menu.back", Icon.EYE, () -> pick(-1));
        x = button(x, w, "mce.editor.menu.look", Icon.STAR, () -> minecraft.setScreen(new LookScreen(this, menus)));
        x = button(x, w, "mce.editor.menu.bare", Icon.EYE, this::toggleBare);
        x = button(x, w, "mce.editor.save", Icon.SAVE, this::save);
        button(x, w, "gui.back", Icon.BACK, this::onClose);
        panel.build();
    }

    private int button(int x, int w, String text, Icon icon, Runnable does) {
        addRenderableWidget(
                new UiButton(Component.translatable(text), x, height - bar() + (small() ? 1 : 4), w, 18, () -> {
                            message = "";
                            does.run();
                        })
                        .icon(icon));
        return x + w + 3;
    }

    <T extends net.minecraft.client.gui.components.AbstractWidget> T widget(T w) {
        return addRenderableWidget(w);
    }

    /** Builds the panel anew. */
    void again() {
        rebuildWidgets();
    }

    private void pick(int i) {
        board.picked = i;
        again();
    }

    private void add(String kind, int w, int h) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", kind);
        o.addProperty("text", I18n.get("mce.editor.menu.new_" + kind));
        o.addProperty("w", w);
        o.addProperty("h", h);
        MenuPart.place(o, (width - w) / 2, (height - h) / 2, width, height);
        board.add(o);
        again();
    }

    private void addPicture() {
        ask("mce.editor.menu.picture", LookTake.PICTURES, p -> {
            String name = LookTake.picture(menus.looks.files, p, null);
            if (name != null) addPicture(name);
            return name != null;
        });
    }

    private void addPicture(String name) {
        menus.looks.pictures.forget();
        var size = menus.looks.pictures.get(name).orElseThrow();
        add(MenuPart.PICTURE, 40, 40);
        float scale = Math.min(1, Math.min(width / 3f / size.width(), height / 3f / size.height()));
        JsonObject o = board.part();
        o.remove("text");
        o.addProperty("file", name);
        o.addProperty("w", Math.max(8, Math.round(size.width() * scale)));
        o.addProperty("h", Math.max(8, Math.round(size.height() * scale)));
        MenuPart p = MenuPart.of(o);
        MenuPart.place(o, (width - p.w()) / 2, (height - p.h()) / 2, width, height);
    }

    /** What to do with a file; false when it is not right. */
    @FunctionalInterface
    interface Take {
        boolean file(Path p);
    }

    void ask(String title, String[] ends, Take take) {
        FileWindow.ask(
                title,
                I18n.get(title),
                ends,
                l -> {
                    if (!l.isEmpty() && !take.file(l.get(0))) message = "! " + I18n.get("mce.editor.menu.bad_file");
                    if (minecraft.screen == this) again();
                },
                () -> {});
    }

    /** A video becomes the background, its sound the music. */
    boolean film(Path from) {
        message = I18n.get("mce.editor.menu.film_making");
        var files = menus.looks.files;
        String film =
                "film_" + Integer.toHexString(from.getFileName().toString().hashCode() & 0xFFFFFF) + ".avi";
        String tone = film.replace(".avi", ".ogg");
        menus.paint.stop(); // the old file may be the same one
        Film.make(from, files.path(film), files.path(tone), m -> {
            message = m.trouble() != null ? "! " + I18n.get(m.trouble()) : I18n.get("mce.editor.menu.film_done");
            if (m.trouble() == null) {
                board.remember();
                board.doc.addProperty("back", "film");
                board.doc.addProperty("file", film);
                if (m.sound()) board.doc.addProperty("music", tone);
            }
            if (minecraft.screen == this) again();
        });
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> all) {
        for (Path p : all) {
            String name = p.getFileName().toString();
            boolean ok;
            if (Film.video(name)) ok = film(p);
            else if (LookTake.tune(name)) ok = panel.tune(p);
            else {
                String taken = LookTake.picture(name) ? LookTake.picture(menus.looks.files, p, null) : null;
                ok = taken != null;
                if (ok) wear(taken);
            }
            if (!ok) message = "! " + I18n.get("mce.editor.menu.bad_file");
        }
        again();
    }

    /** A picture that was pulled in: for the picked button or picture, else the background. */
    private void wear(String name) {
        menus.looks.pictures.forget();
        board.remember();
        JsonObject o = board.part();
        if (o == null || MenuPart.of(o).kind().equals(MenuPart.TEXT)) {
            o = board.doc;
            o.addProperty("back", "picture");
        }
        o.addProperty("file", name);
    }

    private void toggleBare() {
        bare = !bare;
        if (bare) board.picked = -1;
        again();
    }

    private void save() {
        try {
            menus.save(board.doc);
            saved = board.doc.toString();
            message = I18n.get("mce.editor.menu.saved");
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
    }

    @Override
    public void onClose() {
        if (!saved.equals(board.doc.toString()) && !warned) {
            warned = true;
            message = "! " + I18n.get("mce.editor.menu.unsaved");
            return;
        }
        minecraft.setScreen(back == null ? new net.minecraft.client.gui.screens.TitleScreen() : back);
    }

    @Override
    public void added() {
        dev.mce.client.menu.MenuScale.own(Minecraft.getInstance());
        menus.paint.entrance.stay();
    }

    @Override
    public void resize(Minecraft mc, int w, int h) {
        dev.mce.client.menu.MenuScale.own(mc);
        super.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    @Override
    public void removed() {
        menus.paint.stop();
        dev.mce.client.menu.MenuScale.back(Minecraft.getInstance());
    }

    // --- picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        // drawn in render
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        MenuDef m = MenuDef.of(board.doc);
        menus.paint.back(g, m, width, height, () -> renderPanorama(g, partial));
        for (MenuPart p : m.parts()) {
            int x = p.left(width), y = p.top(height);
            boolean lit =
                    bare && p.kind().equals(MenuPart.BUTTON) && mx >= x && mx < x + p.w() && my >= y && my < y + p.h();
            menus.paint.part(g, p, width, height, true, lit, lit ? 1 : 0);
        }
        if (bare) {
            Ui.centered(g, font, I18n.get("mce.editor.menu.bare_hint"), width / 2f, height - 12, Ui.muted());
            return;
        }
        board.render(g, width, height);
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(0, height - bar(), width, height, Ui.deep(0xC0));
        if (!board.busy()) panel.render(g, mx, my);
        for (var r : renderables)
            if (!board.busy() || ((net.minecraft.client.gui.components.AbstractWidget) r).getY() > height - bar())
                r.render(g, mx, my, partial);
        tell(g);
        g.pose().popPose();
        choice.render(g, font, mx, my);
        color.render(g, font, mx, my);
    }

    /** In a small window the lowest buttons of the menu need the place. */
    private boolean small() {
        return height < 260;
    }

    private int bar() {
        return small() ? 20 : 28;
    }

    private void tell(GuiGraphics g) {
        String told = message.isEmpty() ? I18n.get("mce.editor.menu.hint") : message;
        int y = height - bar() - 12, w = font.width(told);
        if (message.isEmpty() && (small() || w + 150 > width)) return; // F1 says it too
        Ui.ribbon(g, width / 2, y - 3, y + 9, w / 2 + 20, Ui.line(), 0.8f);
        Ui.centered(
                g,
                font,
                told,
                width / 2f,
                y,
                told.startsWith("!") ? Ui.red() : message.isEmpty() ? Ui.soft() : Ui.gold());
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        warned = false;
        if (bare) {
            toggleBare();
            return true;
        }
        if (choice.click(mx, my) || color.click(mx, my)) return true;
        if (super.mouseClicked(mx, my, button)) return true;
        if (my > height - bar() || panel.over(mx, my)) return true;
        setFocused(null);
        board.press(mx, my, width, height);
        again();
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (color.drag(mx, my)) return true;
        return board.drag(mx, my, width, height, Mods.shift()) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        color.release();
        if (board.release()) again(); // the panel may have to step aside
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return choice.scroll(sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return color.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (bare) {
            toggleBare();
            return true;
        }
        if (color.key(key)) return true;
        if (choice.open() && key == GLFW.GLFW_KEY_ESCAPE) {
            choice.close();
            return true;
        }
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (ctrl && key == GLFW.GLFW_KEY_S) {
            save();
            return true;
        }
        if (getFocused() instanceof net.minecraft.client.gui.components.EditBox)
            return super.keyPressed(key, scan, mods);
        if (ctrl && key == GLFW.GLFW_KEY_Z) board.back();
        else if (ctrl && key == GLFW.GLFW_KEY_D) board.copy(width, height);
        else if (key == GLFW.GLFW_KEY_DELETE) board.remove();
        else if (board.part() != null && key >= GLFW.GLFW_KEY_RIGHT && key <= GLFW.GLFW_KEY_UP) {
            int step = Mods.shift() ? 10 : 1;
            int dx = key == GLFW.GLFW_KEY_RIGHT ? step : key == GLFW.GLFW_KEY_LEFT ? -step : 0;
            int dy = key == GLFW.GLFW_KEY_DOWN ? step : key == GLFW.GLFW_KEY_UP ? -step : 0;
            board.nudge(dx, dy, width, height);
        } else return super.keyPressed(key, scan, mods);
        again();
        return true;
    }

    boolean bare() {
        return bare;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
