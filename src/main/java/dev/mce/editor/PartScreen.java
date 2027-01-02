package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.play.GrowPicture;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * One large part of a document in a window of its own (D93): what it consists of are leaves at the top, the fields have
 * room, and a character of the leaf stands beside them and does what the line under the mouse says.
 */
final class PartScreen extends Screen {
    private static final int TOP = 24, LEAF = 20, SIDE = 170;

    private final Screen back;
    private final EditorSession session;
    private final DocTree tree;
    private final FormView form;
    private final Saver saver;
    private final String path, list;
    private final WhoDoll doll = new WhoDoll();
    private String message = "";
    /** Which of the list is shown; -1 is the part itself. */
    private int leaf = -1, first;

    private boolean turning, pulled, moved;
    /** The glass of the skills, when the part is about them. */
    private final GrowPicture glass;

    private record Leaf(int index, String name, int x, int w) {}

    PartScreen(Screen back, EditorSession session, DocTree tree, String locale, String path, FormView from) {
        super(Component.literal(FormWords.piece(
                Pieces.context(tree, path, Form.row(tree, path).value().getAsJsonObject()), 0)));
        this.back = back;
        this.session = session;
        this.tree = tree;
        this.path = path;
        list = path + "." + inner(tree, Form.row(tree, path));
        form = from.beside();
        saver = new Saver(session, tree, locale);
        glass = list.endsWith(".skills") ? new GrowPicture(k -> tree.text.getOrDefault(k, k)) : null;
        tree.collapsed.add(list);
        pick(size() > 0 ? 0 : -1);
    }

    /** The window for a part; some have one of their own. */
    static Screen of(Screen back, EditorSession session, DocTree tree, String locale, String path, FormView from) {
        if (Asks.has(Form.row(tree, path).value())) return new AskScreen(back, session, tree, locale, path, from);
        return ComicEditScreen.is(tree, path)
                ? new ComicEditScreen(back, session, tree, locale, path)
                : new PartScreen(back, session, tree, locale, path, from);
    }

    /** All the fields of it, also where there are questions about it. */
    static Screen plain(Screen back, EditorSession session, DocTree tree, String locale, String path, FormView from) {
        return new PartScreen(back, session, tree, locale, path, from);
    }

    /** The list this part consists of, or null when it has none worth a window. */
    static String inner(DocTree tree, DocTree.Row r) {
        if (r == null || r.index() < 0 || !(r.value() instanceof JsonObject o)) return null;
        if (!Pieces.context(tree, r.path(), o).startsWith("action:")) return null;
        if (o.has("type") && o.get("type").getAsString().equals("growth")) return "skills";
        for (var e : o.entrySet()) {
            if (!(e.getValue() instanceof JsonArray a)
                    || a.isEmpty()
                    || !a.get(0).isJsonObject()) continue;
            String of = Pieces.context(
                    tree, r.path() + "." + e.getKey() + "[0]", a.get(0).getAsJsonObject());
            if (!of.isEmpty() && !of.startsWith("action:")) return e.getKey();
        }
        return null;
    }

    private int size() {
        return Form.row(tree, list) != null && Form.row(tree, list).value() instanceof JsonArray a ? a.size() : 0;
    }

    private void pick(int i) {
        form.enter();
        leaf = Math.min(i, size() - 1);
        form.root = leaf < 0 ? path : list + "[" + leaf + "]";
    }

    @Override
    protected void init() {
        session.listen(l -> form.values.forget(), d -> {}, r -> message = saver.result(r));
        form.values.forget();
        int y = height - 24, right = width - 10;
        if (Pieces.context(tree, path, Form.row(tree, path).value().getAsJsonObject())
                .equals("action:map"))
            button("mce.editor.map.edit", right - 486, y, 134, Icon.WORLD, () -> {
                form.enter();
                minecraft.setScreen(new MapEditScreen(this, session, tree, path, this::pick));
            });
        button("mce.editor.tip.look", right - 348, y, 134, Icon.PLAY, () -> {
            form.enter();
            session.trial.begin(tree, Form.row(tree, path).value());
        });
        button("mce.editor.save", right - 210, y, 100, Icon.SAVE, this::save);
        button("gui.back", right - 106, y, 106, Icon.BACK, this::onClose);
    }

    private void button(String text, int x, int y, int w, Icon icon, Runnable does) {
        addRenderableWidget(new UiButton(Component.translatable(text), x, y, w, 18, does).icon(icon));
    }

    private void save() {
        form.enter();
        message = saver.save();
    }

    // --- the leaves ---

    private String name(int i) {
        if (i < 0) return I18n.get("mce.editor.part.all");
        JsonObject o = Form.row(tree, list + "[" + i + "]").value().getAsJsonObject();
        for (String key :
                glass != null ? new String[] {"name"} : new String[] {"kind", "hero", "npc", "item", "name", "text"})
            if (o.get(key) instanceof JsonPrimitive) {
                String s = form.values.text(Form.row(tree, list + "[" + i + "]." + key));
                if (!s.isBlank()) return s;
            }
        return FormWords.piece(Pieces.context(tree, list + "[" + i + "]", o), i) + " " + (i + 1);
    }

    private List<Leaf> leaves() {
        List<Leaf> out = new ArrayList<>();
        int x = 10;
        for (int i = -1; i < size(); i++) {
            if (i >= 0 && i < first) continue;
            String s = Ui.fit(font, name(i), 96);
            int w = font.width(s) + 16 + (i >= 0 && i == leaf ? 12 : 0);
            if (x + w > width - 40 - font.width(more())) break;
            out.add(new Leaf(i, s, x, w));
            x += w + 3;
        }
        return out;
    }

    private String more() {
        return FormWords.add(list.substring(list.lastIndexOf('.') + 1));
    }

    private int moreX(List<Leaf> all) {
        Leaf last = all.get(all.size() - 1);
        return last.x + last.w + (all.size() <= size() ? 14 : 3);
    }

    /** Where the row goes on to the left (-1) or to the right (1), when not all of them have room. */
    private int turn(List<Leaf> all, double mx) {
        if (all.size() > size()) return 0;
        int x = moreX(all) - 13;
        boolean last = all.get(all.size() - 1).index == size() - 1;
        return mx < x || mx >= x + 12 ? 0 : last ? -1 : 1;
    }

    private void turn(int by) {
        first = Math.clamp(first + by, 0, Math.max(0, size() - 1));
    }

    private boolean leafClick(double mx, double my) {
        if (my < TOP || my >= TOP + LEAF) return false;
        List<Leaf> all = leaves();
        for (Leaf l : all) {
            if (mx < l.x || mx >= l.x + l.w) continue;
            if (l.index == leaf && leaf >= 0 && mx >= l.x + l.w - 14) {
                form.take(list + "[" + leaf + "]", true);
                pick(Math.max(leaf - 1, Math.min(0, size() - 1)));
            } else pick(l.index);
            return true;
        }
        int turn = turn(all, mx), x = moreX(all);
        if (turn != 0) {
            if (turn < 0) first = 0;
            else turn(all.size() - 1);
            return true;
        }
        if (mx < x || mx >= x + 20 + font.width(more())) return false;
        form.enter();
        if (glass != null && size() == 0) { // the usual ones become own
            GrowPieces.own(tree, Form.row(tree, path), session.known);
            pick(0);
            return true;
        }
        form.one(list, mx, my + 8, made -> {
            pick(size() - 1);
            while (leaves().stream().noneMatch(l -> l.index == leaf) && first < leaf) first++;
            form.reveal(made, true);
        });
        return true;
    }

    private void leavesRender(GuiGraphics g, int mx, int my) {
        List<Leaf> all = leaves();
        boolean over = my >= TOP && my < TOP + LEAF;
        for (Leaf l : all) {
            boolean on = l.index == leaf, hot = over && mx >= l.x && mx < l.x + l.w;
            Ui.panel(g, l.x, TOP, l.x + l.w, TOP + LEAF - 2);
            if (on) g.fill(l.x + 1, TOP + LEAF - 4, l.x + l.w - 1, TOP + LEAF - 3, Ui.gold());
            else if (hot) g.fill(l.x + 1, TOP + 1, l.x + l.w - 1, TOP + LEAF - 3, Ui.HOVER);
            g.drawString(font, l.name, l.x + 8, TOP + 5, on ? Ui.gold() : hot ? Ui.text() : Ui.soft());
            if (on && l.index >= 0)
                Icon.CROSS.draw(g, l.x + l.w - 13, TOP + 5, hot && mx >= l.x + l.w - 14 ? Ui.red() : Ui.off());
        }
        int x = moreX(all);
        boolean hot = over && mx >= x && mx < x + 20 + font.width(more());
        if (all.size() <= size()) {
            Icon way = all.get(all.size() - 1).index == size() - 1 ? Icon.BACK : Icon.NEXT;
            way.draw(g, x - 12, TOP + 5, over && turn(all, mx) != 0 ? Ui.gold() : Ui.soft());
        }
        Icon.PLUS.draw(g, x + 4, TOP + 5, Ui.green());
        g.drawString(font, more(), x + 17, TOP + 5, hot ? Ui.text() : Ui.soft());
    }

    // --- somebody beside ---

    private boolean somebody() {
        String who = form.shows.who(form.root);
        if (who == null) return false;
        doll.of(who);
        DocTree.Row hot = form.hot;
        JsonElement busy = Form.row(tree, form.root).value().getAsJsonObject().get("doing");
        String does = hot != null && Suggest.source(tree, hot).equals("animation")
                ? hot.value().getAsString()
                : null;
        doll.play(does != null ? does : busy == null ? null : busy.getAsString());
        return true;
    }

    /** What a leaf about a thing shows. */
    private ItemStack thing() {
        JsonElement id = Form.row(tree, form.root).value().getAsJsonObject().get("item");
        ResourceLocation item = id instanceof JsonPrimitive ? ResourceLocation.tryParse(id.getAsString()) : null;
        return item == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(item));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!alive()) return;
        super.render(g, mx, my, partial);
        Deco.title(g, font, title.getString() + (tree.dirty ? " *" : ""), 10, 9);
        leavesRender(g, mx, my);
        boolean who = somebody();
        ItemStack thing = who ? ItemStack.EMPTY : thing();
        int top = TOP + LEAF + 2, bottom = height - 32;
        form.place(10, top, width - 10 - (glass != null || who || !thing.isEmpty() ? SIDE + 6 : 0), bottom);
        form.render(g, mx, my, partial);
        if (glass != null) {
            glass.of(Form.row(tree, path).value().getAsJsonObject(), SIDE, bottom - top);
            glass.draw(g, width - 10 - SIDE, top, width - 10, bottom, leaf);
        } else if (who) {
            doll.figure.layout(width - 10 - SIDE, top, width - 10, bottom);
            doll.render(g);
        } else if (!thing.isEmpty()) {
            Ui.inset(g, width - 10 - SIDE, top, width - 10, bottom);
            g.pose().pushPose();
            g.pose().translate(width - 10 - SIDE / 2f - 40, (top + bottom) / 2f - 40, 0);
            g.pose().scale(5, 5, 1);
            g.renderItem(thing, 0, 0);
            g.pose().popPose();
        }
        String error = form.trouble(mx, my), told = error != null ? "! " + error : message;
        if (!told.isEmpty())
            g.drawString(
                    font,
                    Ui.fit(
                            font,
                            told,
                            width - 380 - (title.getString().equals(FormWords.piece("action:map", 0)) ? 138 : 0)),
                    10,
                    height - 19,
                    told.startsWith("!") ? Ui.red() : Ui.gold());
        form.renderBox(g, mx, my);
    }

    /** Going back in the changes may have taken the part away. */
    private boolean alive() {
        if (Form.row(tree, path) == null) {
            onClose();
            return false;
        }
        if (leaf >= size()) pick(size() - 1);
        return true;
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (form.busy() && form.click(mx, my)) return true;
        if (leafClick(mx, my) || form.click(mx, my)) return true;
        int skill = glass == null || mx < width - 10 - SIDE ? -1 : glass.at(mx, my);
        if (skill >= 0) {
            form.enter();
            if (size() == 0) GrowPieces.own(tree, Form.row(tree, path), session.known);
            pick(skill);
            pulled = glass.place(mx, my) != null;
            return true;
        }
        turning = form.shows.who(form.root) != null && doll.figure.over(mx, my);
        return turning || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (pulled && Form.row(tree, form.root) != null) { // a skill goes to another place of the picture
            JsonArray at = new JsonArray();
            for (double d : glass.place(mx, my)) at.add(d);
            if (!moved) tree.put(Form.row(tree, form.root), "at", at); // one step to undo
            else Form.row(tree, form.root).value().getAsJsonObject().add("at", at);
            moved = true;
            return true;
        }
        if (turning) doll.figure.turn(dx, dy);
        return turning || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        turning = false;
        pulled = moved = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (form.scroll(mx, my, dy)) return true;
        if (my >= TOP && my < TOP + LEAF) turn(-(int) Math.signum(dy));
        else if (doll.figure.over(mx, my)) doll.figure.zoom(mx, my, dy);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return form.type(c, mods) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_F && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            form.find();
            return true;
        }
        if (form.key(key, scan, mods)) return true;
        if (key == GLFW.GLFW_KEY_S && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            save();
            return true;
        }
        return tree.history.key(tree, key, mods) || super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        if (glass != null) glass.close();
    }

    @Override
    public void onClose() {
        form.enter();
        tree.collapsed.remove(list);
        minecraft.setScreen(back);
    }
}
