package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.play.ComicPage;
import dev.mce.client.play.ComicWords;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * A comic is made on its own page (D108): a picture is taken in the world, moved and made closer in its frame; bubbles
 * are pulled with the mouse and their words are written at once.
 */
final class ComicEditScreen extends ComicDesk {
    private enum Held {
        NONE,
        PICTURE,
        WORDS,
        TIP
    }

    private Held held = Held.NONE;
    private double grabX, grabY;
    /** The thing that is pulled as it was, so that one pull is one step back. */
    private JsonObject moved;

    ComicEditScreen(Screen back, EditorSession session, DocTree tree, String locale, String path) {
        super(back, session, tree, locale, path);
    }

    // --- the window ---

    @Override
    protected void init() {
        session.listen(l -> {}, d -> {}, this::answer);
        words = new EditBox(font, 10, height - 46, Math.min(260, width - 300), 18, Component.empty());
        words.setMaxLength(400);
        lay();
        buttons();
    }

    @Override
    void buttons() {
        clearWidgets();
        int y = height - 24, x = 10;
        JsonObject p = panel(), w = said();
        x = button("mce.editor.comic.add", x, y, Icon.PLUS, this::more);
        String style = ComicPage.style(comic());
        x = button(
                Component.translatable("mce.editor.comic.style", name("style", style)), x, y, Icon.EFFECT, this::style);
        button("gui.back", width - 94, y, 84, Icon.BACK, this::onClose);
        button("mce.editor.save", width - 194, y, 96, Icon.SAVE, () -> {
            written();
            message = saver.save();
        });
        button("mce.editor.tip.look", width - 332, y, 134, Icon.PLAY, () -> {
            written();
            session.trial.begin(tree, comic());
        });
        y = height - 46;
        x = 10;
        if (w != null) {
            addRenderableWidget(words);
            x = words.getX() + words.getWidth() + 4;
            x = button(name("kind", kind(w)), x, y, Icon.TALK, () -> kind(1));
            button("mce.editor.comic.drop_words", x, y, Icon.TRASH, this::drop);
        } else if (p != null) {
            x = button("mce.editor.comic.take", x, y, Icon.CAMERA, this::take);
            x = button("mce.editor.comic.file", x, y, Icon.FOLDER, this::file);
            x = button(
                    "mce.editor.comic.words",
                    x,
                    y,
                    Icon.TALK,
                    () -> say(0.35, 0.2 + 0.25 * (panel().get("words") instanceof JsonArray a ? a.size() : 0)));
            x = button(name("size", size(p)), x, y, Icon.AXES, this::size);
            x = turn("mce.editor.comic.before", x, y, "<", () -> shift(-1));
            x = turn("mce.editor.comic.after", x, y, ">", () -> shift(1));
            icon("mce.editor.comic.drop", x, y, Icon.TRASH, this::drop);
        }
    }

    private int button(String key, int x, int y, Icon icon, Runnable does) {
        return button(Component.translatable(key), x, y, icon, does);
    }

    private int button(Component text, int x, int y, Icon icon, Runnable does) {
        int w = font.width(text) + 28;
        addRenderableWidget(new UiButton(text, x, y, w, 18, does).icon(icon));
        return x + w + 4;
    }

    private void button(String key, int x, int y, int w, Icon icon, Runnable does) {
        addRenderableWidget(new UiButton(Component.translatable(key), x, y, w, 18, does).icon(icon));
    }

    private int icon(String tip, int x, int y, Icon icon, Runnable does) {
        return small(new UiButton(Component.empty(), x, y, 20, 18, does).icon(icon), tip);
    }

    private int turn(String tip, int x, int y, String sign, Runnable does) {
        return small(new UiButton(Component.literal(sign), x, y, 20, 18, does), tip);
    }

    private int small(UiButton b, String tip) {
        b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(tip)));
        addRenderableWidget(b);
        return b.getX() + 24;
    }

    // --- how it looks ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (Form.row(tree, path) == null) {
            onClose();
            return;
        }
        g.fill(0, 0, width, height, 0xFF0B0E18);
        String style = ComicPage.style(comic());
        if (!pages.isEmpty()) {
            ComicPage p = pages.get(page);
            p.sheet(g, style, 7, 1);
            for (ComicPage.Cell c : p.cells) if (!c.o.has("picture")) empty(g, c);
            p.draw(g, style, 1);
            for (ComicPage.Cell c : p.cells) {
                if (c.index == picked) ComicPage.border(g, c, Ui.gold(), 1, 1);
                JsonArray all = words(c);
                for (int i = 0; i < all.size(); i++) {
                    JsonObject w = all.get(i).getAsJsonObject();
                    ComicWords.draw(g, w, spot(p, c, w, i), style, 1, 1);
                    if (c.index == picked && i == word) marks(g, w, spot(p, c, w, i));
                }
            }
            turns(g, mx, my);
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        Deco.title(g, font, title.getString() + (tree.dirty ? " *" : ""), 10, 7);
        String tip = !message.isEmpty()
                ? message
                : I18n.get("mce.editor.comic.tip" + (said() != null ? ".words" : panel() != null ? ".panel" : ""));
        tip = Ui.fit(font, tip, width - 130);
        g.drawString(font, tip, width - 10 - font.width(tip), 7, message.startsWith("!") ? Ui.red() : Ui.soft());
        for (var r : renderables) r.render(g, mx, my, partial);
        g.pose().popPose();
    }

    private ComicWords.Spot spot(ComicPage p, ComicPage.Cell c, JsonObject w, int i) {
        boolean writes = c.index == picked && i == word && !words.getValue().isBlank();
        return ComicWords.spot(p, c, w, writes ? words.getValue() : text(w), i);
    }

    private void empty(GuiGraphics g, ComicPage.Cell c) {
        int cx = (c.left() + c.right()) / 2, cy = (c.y0 + c.y1) / 2;
        String s = Ui.fit(font, I18n.get("mce.editor.comic.empty"), c.right() - c.left() - 24);
        Icon.CAMERA.draw(g, cx - 5, cy - 14, Ui.soft());
        g.drawString(font, s, cx - font.width(s) / 2, cy + 2, Ui.soft(), false);
    }

    private void marks(GuiGraphics g, JsonObject w, ComicWords.Spot s) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        g.renderOutline(s.x0() - 3, s.y0() - 3, s.x1() - s.x0() + 6, s.y1() - s.y0() + 6, Ui.gold());
        if (ComicWords.tail(w)) {
            g.fill(s.tx() - 4, s.ty() - 4, s.tx() + 4, s.ty() + 4, 0xFF101018);
            g.fill(s.tx() - 3, s.ty() - 3, s.tx() + 3, s.ty() + 3, Ui.gold());
        }
        g.pose().popPose();
    }

    private void turns(GuiGraphics g, int mx, int my) {
        if (pages.size() < 2) return;
        int cy = pages.get(page).top + (pages.get(page).bottom - pages.get(page).top) / 2;
        if (page > 0) Icon.BACK.draw(g, 8, cy - 5, mx < 24 ? Ui.gold() : Ui.text());
        if (page < pages.size() - 1) Icon.NEXT.draw(g, width - 18, cy - 5, mx > width - 24 ? Ui.gold() : Ui.text());
        String s = (page + 1) + " / " + pages.size();
        g.drawString(font, s, (width - font.width(s)) / 2, 7, Ui.soft());
    }

    // --- the mouse ---

    private void down(double mx, double my, int button) {
        grabX = mx;
        grabY = my;
        held = Held.NONE;
        if (pages.isEmpty()) return;
        ComicPage p = pages.get(page);
        if (pages.size() > 1 && (mx < 24 || mx > width - 24) && my > 24) {
            page = Mth.clamp(page + (mx < 24 ? -1 : 1), 0, pages.size() - 1);
            pick(-1, -1);
            return;
        }
        ComicPage.Cell mine = cell();
        if (said() != null
                && mine != null
                && ComicWords.tail(said())
                && spot(p, mine, said(), word).tip(mx, my)) {
            grab(Held.TIP, said());
            return;
        }
        for (int k = p.cells.size() - 1; k >= 0; k--) {
            ComicPage.Cell c = p.cells.get(k);
            JsonArray all = words(c);
            for (int i = all.size() - 1; i >= 0; i--) {
                if (!spot(p, c, all.get(i).getAsJsonObject(), i).over(mx, my)) continue;
                boolean again = c.index == picked && i == word;
                if (!again) pick(c.index, i);
                if (button == 1) kind(1);
                else grab(Held.WORDS, said());
                return;
            }
        }
        for (ComicPage.Cell c : p.cells) {
            if (!c.over(mx, my)) continue;
            if (c.index != picked || word >= 0) pick(c.index, -1);
            if (button == 1) say(cell().partX(mx), cell().partY(my));
            else if (c.o.has("picture")) grab(Held.PICTURE, panel());
            return;
        }
        pick(-1, -1);
    }

    private void grab(Held what, JsonObject o) {
        held = what;
        moved = o.deepCopy();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (my < 22 || my > height - 50) return true;
        down(mx, my, button);
        return true;
    }

    private static double part(JsonObject o, String key, int i, double usual) {
        return o.get(key) instanceof JsonArray a ? a.get(i).getAsDouble() : usual;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        ComicPage.Cell c = cell();
        if (held == Held.NONE || c == null) return super.mouseDragged(mx, my, button, dx, dy);
        double w = c.right() - c.left(), h = c.y1 - c.y0, x = (mx - grabX) / w, y = (my - grabY) / h;
        switch (held) {
            case PICTURE ->
                c.o.add(
                        "shift",
                        two(
                                Mth.clamp(part(moved, "shift", 0, 0) - x * 2, -1, 1),
                                Mth.clamp(part(moved, "shift", 1, 0) - y * 2, -1, 1)));
            case WORDS -> {
                ComicPage p = pages.get(page);
                var was =
                        ComicWords.spot(p, c, moved, words.getValue().isBlank() ? text(moved) : words.getValue(), word);
                double cx = c.partX((was.x0() + was.x1()) / 2.0), cy = c.partY((was.y0() + was.y1()) / 2.0);
                said().add("at", two(Mth.clamp(cx + x, 0, 1), Mth.clamp(cy + y, 0, 1)));
            }
            default -> said().add("to", two(Mth.clamp(c.partX(mx), 0, 1), Mth.clamp(c.partY(my), 0, 1)));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (held != Held.NONE && (Math.abs(mx - grabX) > 1 || Math.abs(my - grabY) > 1)) {
            // put back and changed once more, so that the way back knows the state before
            String at = held == Held.PICTURE ? at() : at() + ".words[" + word + "]";
            DocTree.Row r = Form.row(tree, at);
            JsonObject now = r.value().getAsJsonObject().deepCopy(),
                    live = r.value().getAsJsonObject();
            List.copyOf(live.keySet()).forEach(live::remove);
            moved.entrySet().forEach(e -> live.add(e.getKey(), e.getValue()));
            tree.replace(Form.row(tree, at), now);
            lay();
        }
        held = Held.NONE;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        ComicPage.Cell c = cell();
        if (c == null || !c.over(mx, my) || !c.o.has("picture")) return true;
        double zoom = c.o.has("zoom") ? c.o.get("zoom").getAsDouble() : 1;
        double to = Math.round(Mth.clamp(zoom * (sy > 0 ? 1.1 : 1 / 1.1), 1, 4) * 100) / 100.0;
        if (to != zoom) panel("zoom", to == 1 ? null : new JsonPrimitive(to));
        return true;
    }

    // --- keys ---

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (words.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) pick(picked, -1);
            else words.keyPressed(key, scan, mods);
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE) {
            drop();
            return true;
        }
        if (key == GLFW.GLFW_KEY_S && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            written();
            message = saver.save();
            return true;
        }
        if (tree.history.key(tree, key, mods)) {
            words.setValue(""); // what is written belongs to the state before
            picked = word = -1;
            if (Form.row(tree, path) == null) onClose();
            else {
                lay();
                buttons();
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        if (Form.row(tree, path) != null) written();
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
