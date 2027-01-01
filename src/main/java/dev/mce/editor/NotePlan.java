package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.story.Sheet;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Focus;
import dev.mce.runtime.net.KitPayloads;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Something to read (D240): the sheet as the player holds it, written on by a click; and where in the world it is found. */
final class NotePlan extends Plan {
    private static final String ITSELF = "title from look", PAGES = "pages";
    private static final int WIDE = 230, TALL = 260, FOOT = 18;

    private int left, top, right, bottom;
    private Sheet sheet;
    /** Which sheet is seen; a long page goes on over the next one. */
    private int seen, of = -1;
    private float scale = 1;
    private int x, y, tall;

    NotePlan(StudioScreen on) {
        super(on);
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Block> itself = cards(), pages = cards();
        String from = text(d, "from");
        itself.add(Block.own(Icon.NOTE, VIOLET, big(EditorText.value("look", look())), text(d, "title") + (from.isEmpty() ? "" : "\n" + from), ITSELF));
        List<JsonElement> all = list(PAGES);
        for (int i = 0; i < all.size(); i++)
            pages.add(Block.of(Icon.TEXT, GOLD, say("note.page", i + 1), words(all.get(i).getAsString()), PAGES + "[" + i + "]"));
        pages.add(Block.empty(Icon.PLUS, say("note.more"), this::more));
        return List.of(new Group(say("note.itself"), "", itself), new Group(say("note.pages"), PAGES, pages));
    }

    private String look() {
        return tree.doc.has("look") ? Suggest.text(tree.doc, "look") : "paper";
    }

    /** What is being written now is seen at once. */
    private String words(String key) {
        String now = on.form.written(key);
        String said = now != null ? now + "_" : tree.text.getOrDefault(key, "");
        return said.equals("...") ? "" : said;
    }

    private void more() {
        element(PAGES, "page");
    }

    private void on(String look) {
        on.form.enter();
        tree.history.remember(tree);
        tree.doc.addProperty("look", look);
        tree.dirty = true;
        on.pick(Block.own(Icon.NOTE, 0, "", "", ITSELF));
    }

    @Override
    void tiles(Card c) {
        c.tile(Icon.TEXT, say("note.more"), false, this::more);
        c.tile(Icon.PENCIL, say("note.from"), false, () -> write("from"));
        c.tile(Icon.REACH, say("note.where"), false, this::where);
        for (String l : List.of("paper", "stone", "screen")) c.tile(Icon.NOTE, big(EditorText.value("look", l)), l.equals(look()), () -> on(l));
    }

    /** The author shows the block it lies on: an event opens it there. */
    private void where() {
        on.form.enter();
        String name = text(tree.doc, "title"), called = say("note.event", name.isEmpty() ? tree.id : name);
        Runnable go = () -> {
            String id = tree.id + "_read";
            for (int n = 2; session.known.has("trigger", id); n++) id = tree.id + "_read_" + n;
            DocTree event = Templates.fresh("trigger", id);
            WhenScreen.put(event, "use", "", session.known);
            event.doc.addProperty("prompt", event.newKey("prompt", say("note.read")));
            event.doc.addProperty("repeat", "always");
            JsonObject opens = new JsonObject();
            opens.addProperty("type", "note");
            opens.addProperty("note", tree.id);
            JsonArray does = new JsonArray();
            does.add(opens);
            event.doc.add("actions", does);
            event.begun = null;
            event.call(called);
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(on);
            SpotEdit.first(session, event, () -> Opened.show(on, session, event, mc.options.languageCode));
        };
        if (tree.dirty) on.saver.leave(go); // the event can only name what is there
        else go.run();
    }

    @Override
    Focus focus(Block b) {
        return Focus.HERE;
    }

    // --- the sheet ---

    @Override
    boolean eyes() {
        return true;
    }

    @Override
    String hint() {
        return say("note.hint");
    }

    @Override
    void place(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    private void lay() {
        List<String> pages = list(PAGES).stream().map(e -> words(e.getAsString())).toList();
        String title = tree.doc.has("title") ? words(Suggest.text(tree.doc, "title")) : "";
        Optional<String> from = tree.doc.has("from") ? Optional.of(words(Suggest.text(tree.doc, "from"))) : Optional.empty();
        sheet = new Sheet(new KitPayloads.Note(tree.id, title, pages, from, look()), s -> s);
        sheet.fit(Minecraft.getInstance().font, WIDE, TALL);
        tall = Math.min(TALL, sheet.height());
        scale = Math.min(1, Math.min((bottom - top - FOOT - 10f) / tall, (right - left - 12f) / WIDE));
        x = Math.round((left + right - WIDE * scale) / 2);
        y = Math.round((top + bottom - FOOT - tall * scale) / 2);
        Block b = on.picked();
        int page = b != null && b.path().startsWith(PAGES) ? b.index() : -1;
        if (page != of && page >= 0) seen = sheet.first(page);
        of = page;
        seen = Math.clamp(seen, 0, sheet.pages() - 1);
    }

    @Override
    void render(GuiGraphics g, double mx, double my) {
        lay();
        var font = Minecraft.getInstance().font;
        g.fill(left, top, right, bottom, 0x80080A10);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        sheet.render(g, font, 0, 0, WIDE, tall, seen, 1);
        g.pose().popPose();
        if (sheet.pages() < 2) return;
        int middle = (left + right) / 2, foot = foot();
        for (int by : new int[] {-1, 1}) {
            boolean may = seen + by >= 0 && seen + by < sheet.pages(), hot = may && arrow(mx, my) == by;
            g.drawString(font, by < 0 ? "<" : ">", middle + by * 12 - 2, foot + 4, !may ? Ui.muted() : hot ? Ui.gold() : 0xFFE4E8F2, false);
        }
    }

    private int foot() {
        return Math.round(y + tall * scale) + 3;
    }

    private int arrow(double mx, double my) {
        int middle = (left + right) / 2;
        if (sheet.pages() < 2 || my < foot() || my > foot() + 16 || Math.abs(mx - middle) > 24) return 0;
        return mx < middle ? -1 : 1;
    }

    @Override
    boolean press(double mx, double my) {
        if (sheet == null || mx < left || mx >= right || my < top || my >= bottom) return false;
        int by = arrow(mx, my);
        if (by != 0) {
            on.form.enter();
            seen = Math.clamp(seen + by, 0, sheet.pages() - 1);
            of = sheet.page(seen);
            on.pick(Block.of(Icon.TEXT, 0, "", "", PAGES + "[" + of + "]"));
            return true;
        }
        double v = (my - y) / scale;
        if (mx < x || mx >= x + WIDE * scale || v < 0 || v >= tall) return true; // the world behind is not touched
        if (v < Sheet.HEAD) write("title");
        else if (sheet.signed(seen, v)) write("from");
        else {
            String path = PAGES + "[" + sheet.page(seen) + "]";
            of = sheet.page(seen);
            on.pick(Block.of(Icon.TEXT, 0, "", "", path));
            on.form.reveal(path, true);
        }
        return true;
    }

    private void write(String field) {
        on.form.enter();
        if (!tree.doc.has(field)) {
            tree.history.remember(tree);
            tree.doc.addProperty(field, tree.newKey(field, ""));
            tree.dirty = true;
        }
        on.pick(Block.own(Icon.NOTE, 0, "", "", ITSELF));
        on.form.reveal(field, true);
    }
}
