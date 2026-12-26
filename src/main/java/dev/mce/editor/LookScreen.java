package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.look.Looks;
import dev.mce.client.menu.Menus;
import dev.mce.client.menu.Worlds;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.core.Look;
import dev.mce.core.Look.Tone;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** Colours and pictures of all windows (D70). What is changed is seen at once, in this window too. */
final class LookScreen extends Screen {
    private static final int LEFT = 8, WIDE = 150, ROW = 14, TOP = 26;

    private final Screen back;
    private final Menus menus;
    private final Looks looks;
    private final Choice choice = new Choice();
    private final ColorBox color = new ColorBox();
    private final Deque<JsonObject> undo = new ArrayDeque<>();
    private String piece = Looks.PIECES.get(0);
    private String message = "";
    private JsonObject saved;

    LookScreen(Screen back, Menus menus) {
        super(Component.translatable("mce.editor.look.title"));
        this.back = back;
        this.menus = menus;
        this.looks = menus.looks;
        saved = looks.doc();
    }

    @Override
    protected void init() {
        int x = 8, w = Math.min(110, (width - 16) / 5 - 3), y = height - 24;
        x = button(x, y, w, "mce.editor.look.ready", Icon.STAR, this::ready);
        String on = I18n.get(dev.mce.MceServices.look().ornaments() ? "gui.yes" : "gui.no");
        UiButton o = new UiButton(Component.translatable("mce.editor.look.ornaments", on), x, y, w, 18, () -> {
            JsonObject d = change();
            d.addProperty("ornaments", !dev.mce.MceServices.look().ornaments());
            wear(d);
        });
        addRenderableWidget(o);
        x += w + 3;
        x = button(x, y, w, "mce.editor.look.pack", Icon.FOLDER, this::pack);
        x = button(x, y, w, "mce.editor.save", Icon.SAVE, this::save);
        button(x, y, w, "gui.back", Icon.BACK, this::onClose);
        pieces();
        String style = StyleScreen.name(looks.style());
        addRenderableWidget(new UiButton(
                        Component.translatable("mce.editor.look.style", style), width - 236, 4, 200, 18, () -> {
                            minecraft.setScreen(new StyleScreen(this, looks.styles, looks.style(), s -> {
                                JsonObject d = change();
                                d.addProperty("style", s);
                                wear(d);
                            }));
                        })
                .icon(Icon.STAR));
    }

    private int button(int x, int y, int w, String text, Icon icon, Runnable does) {
        addRenderableWidget(new UiButton(Component.translatable(text), x, y, w, 18, does).icon(icon));
        return x + w + 3;
    }

    // --- own pictures ---

    private int middle() {
        return LEFT + WIDE + 8;
    }

    private void pieces() {
        int x = middle() + 6, y = TOP + 16;
        for (String p : Looks.PIECES) {
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.look." + p), x, y, 128, 16, () -> {
                        piece = p;
                        rebuildWidgets();
                    })
                    .picked(p.equals(piece)));
            y += 18;
        }
        y += 4;
        boolean has = dev.mce.MceServices.look().slice(piece) != null;
        addRenderableWidget(new UiButton(
                        Component.translatable("mce.editor.look.file"),
                        x,
                        y,
                        has ? 109 : 128,
                        16,
                        () -> FileWindow.ask(
                                "mce.editor.look.file",
                                I18n.get("mce.editor.look." + piece),
                                LookTake.PICTURES,
                                l -> take(l.get(0)),
                                () -> {}))
                .icon(Icon.FOLDER));
        if (!has) return;
        addRenderableWidget(
                new UiButton(Component.translatable("mce.editor.menu.clear"), x + 112, y, 16, 16, this::drop)
                        .icon(Icon.CROSS));
        step(x, y + 18, "picture");
        step(x, y + 36, "screen");
    }

    /** Less and more of a corner; the words between them are drawn. */
    private void step(int x, int y, String key) {
        for (int k = -1; k <= 1; k += 2) {
            int by = k;
            addRenderableWidget(new UiButton(
                    Component.literal(k < 0 ? "-" : "+"), k < 0 ? x : x + 112, y, 16, 16, () -> {
                        Look.Slice s = dev.mce.MceServices.look().slice(piece);
                        JsonObject d = change();
                        if (!d.has("corners")) d.add("corners", new JsonObject());
                        JsonObject all = d.getAsJsonObject("corners");
                        JsonObject c = new JsonObject();
                        c.addProperty("picture", Math.max(0, s.corner() + (key.equals("picture") ? by : 0)));
                        c.addProperty("screen", Math.max(0, s.size() + (key.equals("screen") ? by : 0)));
                        all.add(piece, c);
                        wear(d);
                    }));
        }
    }

    private void take(Path file) {
        boolean ok = LookTake.picture(looks.files, file, piece + ".png") != null;
        message = ok ? "" : "! " + I18n.get("mce.editor.menu.bad_file");
        looks.pictures.forget();
        wear(looks.doc());
    }

    private void drop() {
        try {
            Files.deleteIfExists(looks.files.path(piece + ".png"));
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
        looks.pictures.forget();
        wear(looks.doc());
    }

    @Override
    public void onFilesDrop(List<Path> all) {
        if (!all.isEmpty()) take(all.get(0));
    }

    // --- changes ---

    /** The look to change; what it was can be taken back. */
    private JsonObject change() {
        undo.push(looks.doc());
        return looks.doc();
    }

    private void wear(JsonObject d) {
        looks.wear(d);
        rebuildWidgets();
    }

    private void paint(Tone t, int rgb) {
        JsonObject d = looks.doc();
        if (!d.has("colors")) d.add("colors", new JsonObject());
        d.getAsJsonObject("colors").addProperty(t.id(), LookTake.hex(rgb));
        looks.wear(d);
    }

    private void ready() {
        List<String> words = ReadyLooks.NAMES.stream()
                .map(n -> I18n.get("mce.editor.look.ready." + n))
                .toList();
        choice.open(font, 8, height - 30, width, height - 26, words, i -> {
            JsonObject d = change();
            JsonObject colors = ReadyLooks.colors(i);
            if (colors.isEmpty()) d.remove("colors");
            else d.add("colors", colors);
            wear(d);
        });
    }

    private void save() {
        try {
            looks.save();
            saved = looks.doc();
            message = I18n.get("mce.editor.menu.saved");
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
    }

    /** The look, the menu and the world of a new game, ready to be given away. */
    private void pack() {
        save();
        try {
            Path zip = looks.files.pack("story_look");
            for (var p : dev.mce.client.menu.MenuDef.of(menus.doc()).parts()) {
                if (!p.act().equals("new_game") || p.arg().isBlank()) continue;
                Path to = Worlds.ready().resolve(p.arg());
                var from = Worlds.template(p.arg());
                if (from.isPresent() && !Files.exists(to)) Worlds.clean(from.get(), to);
            }
            message = I18n.get("mce.editor.look.packed", zip.getFileName().toString());
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
    }

    @Override
    public void onClose() {
        looks.wear(saved); // what was not saved is gone
        minecraft.setScreen(back);
    }

    // --- picture ---

    private Tone at(double mx, double my) {
        int i = (int) Math.floor((my - TOP - 15) / ROW);
        return mx < LEFT || mx >= LEFT + WIDE || i < 0 || i >= Tone.values().length ? null : Tone.values()[i];
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Deco.title(g, font, title.getString(), 10, 9);
        int bottom = height - 40, mid = middle();
        Ui.panel(g, LEFT, TOP, LEFT + WIDE, bottom);
        Ui.panel(g, mid, TOP, mid + 140, bottom);
        g.drawString(font, I18n.get("mce.editor.look.colors"), LEFT + 8, TOP + 5, Ui.gold());
        g.drawString(font, I18n.get("mce.editor.look.pictures"), mid + 8, TOP + 5, Ui.gold());
        Tone over = choice.open() || color.open() ? null : at(mx, my);
        for (Tone t : Tone.values()) {
            int y = TOP + 15 + t.ordinal() * ROW;
            if (t == over) g.fill(LEFT + 3, y, LEFT + WIDE - 3, y + ROW, Ui.HOVER);
            g.fill(LEFT + 8, y + 2, LEFT + 24, y + 12, 0xFF000000 | Ui.tone(t));
            Ui.frame(g, LEFT + 7, y + 1, LEFT + 25, y + 13, Ui.soft());
            g.drawString(font, I18n.get("mce.editor.look.tone." + t.id()), LEFT + 30, y + 3, Ui.text(), false);
        }
        Look.Slice s = dev.mce.MceServices.look().slice(piece);
        if (s != null) {
            int y = TOP + 16 + Looks.PIECES.size() * 18 + 4 + 18 + 4;
            Ui.centered(g, font, I18n.get("mce.editor.look.corner_picture", s.corner()), mid + 70, y, Ui.soft());
            Ui.centered(g, font, I18n.get("mce.editor.look.corner_screen", s.size()), mid + 70, y + 18, Ui.soft());
        }
        sample(g, mid + 150, TOP, width - 10, bottom);
        for (var r : renderables) r.render(g, mx, my, partial);
        String told = message.isEmpty() ? I18n.get("mce.editor.look.hint") : message;
        g.drawString(
                font,
                told,
                10,
                height - 35,
                told.startsWith("!") ? Ui.red() : message.isEmpty() ? Ui.soft() : Ui.gold());
        choice.render(g, font, mx, my);
        color.render(g, font, mx, my);
    }

    /** A bit of everything, to see the look on. */
    private void sample(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (x1 - x0 < 120) return;
        Ui.panel(g, x0, y0, x1, y1);
        int cx = (x0 + x1) / 2, w = x1 - x0;
        Deco.heading(g, font, I18n.get("mce.editor.look.sample"), cx, y0 + 12, w / 2 - 14, Ui.gold());
        g.drawString(font, I18n.get("mce.editor.look.tone.text"), x0 + 14, y0 + 34, Ui.text());
        g.drawString(font, I18n.get("mce.editor.look.tone.soft"), x0 + 14, y0 + 46, Ui.soft());
        g.drawString(font, I18n.get("mce.editor.look.tone.muted"), x0 + 14, y0 + 58, Ui.muted());
        Ui.inset(g, x0 + 12, y0 + 74, x1 - 12, y0 + 94);
        g.drawString(font, I18n.get("mce.editor.look.tone.inset"), x0 + 18, y0 + 80, Ui.text());
        String[] states = {"button", "button_hover", "button_picked", "button_off"};
        for (int i = 0; i < states.length; i++) {
            int bw = (w - 30) / 2, bx = x0 + 12 + i % 2 * (bw + 6), by = y0 + 102 + i / 2 * 24;
            UiButton.face(g, bx, by, bx + bw, by + 18, i != 3, i == 1, i == 2, false, i == 1 || i == 2 ? 1 : 0);
            String s = Ui.fit(font, I18n.get("mce.editor.look." + states[i]), bw - 4);
            int ink = i == 3 ? Ui.off() : i == 2 ? Ui.gold() : i == 1 ? Ui.text() : Ui.soft();
            Ui.centered(g, font, s, bx + bw / 2f, by + 5, ink);
        }
        int y = y0 + 158;
        if (y + 60 > y1) return;
        ItemStack[] items = {new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BREAD), new ItemStack(Items.MAP)};
        for (int i = 0; i < items.length; i++) {
            int cw = Math.min(50, (w - 36) / 3), ox = cx + (i - 1) * (cw + 6);
            Ui.panel(g, ox - cw / 2, y, ox + cw / 2, y + 46);
            g.renderItem(items[i], ox - 8, y + 8);
            Ui.centered(g, font, "" + (i + 2) * 3, ox, y + 32, i == 0 ? Ui.red() : i == 1 ? Ui.gold() : Ui.green());
        }
        if (y + 80 < y1) Ui.ribbon(g, cx, y + 56, y + 72, w / 2 - 24, Ui.gold(), 1);
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        message = "";
        if (choice.click(mx, my) || color.click(mx, my)) return true;
        Tone t = at(mx, my);
        if (t == null || my > height - 40) return super.mouseClicked(mx, my, button);
        if (button == 1) { // as it is usually
            JsonObject d = change();
            if (d.has("colors")) d.getAsJsonObject("colors").remove(t.id());
            wear(d);
            return true;
        }
        int y = Math.min((int) my, height - ColorBox.HEIGHT - 4);
        color.open(LEFT + WIDE + 4, y, Ui.tone(t) & 0xFFFFFF, () -> undo.push(looks.doc()), c -> paint(t, c));
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return color.drag(mx, my) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return color.release() || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return color.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (color.key(key)) return true;
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (ctrl && key == GLFW.GLFW_KEY_Z && !undo.isEmpty()) {
            wear(undo.pop());
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_S) {
            save();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
