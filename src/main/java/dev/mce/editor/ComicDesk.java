package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.play.ComicPage;
import dev.mce.client.play.ComicWords;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** What the window of a comic does with the document (D108): pictures, their order, words. */
abstract class ComicDesk extends Screen {
    private static final List<String> SIZES = List.of("small", "wide", "row", "page");
    static final List<String> KINDS = List.of("say", "think", "shout", "box", "boom");

    final Screen back;
    final EditorSession session;
    final DocTree tree;
    final Saver saver;
    final String path;

    List<ComicPage> pages = List.of();
    int page, picked = -1, word = -1;

    /** The words are written as soon as the click that made them is over. */
    boolean writes;

    EditBox words;
    String message = "";
    int waits = -1;

    ComicDesk(Screen back, EditorSession session, DocTree tree, String locale, String path) {
        super(Component.translatable("mce.editor.piece.comic"));
        this.back = back;
        this.session = session;
        this.tree = tree;
        this.path = path;
        saver = new Saver(session, tree, locale);
    }

    static boolean is(DocTree tree, String path) {
        DocTree.Row r = Form.row(tree, path);
        return r != null
                && r.value() instanceof JsonObject o
                && o.has("type")
                && o.get("type").getAsString().equals("comic");
    }

    // --- the document ---

    JsonObject comic() {
        return Form.row(tree, path).value().getAsJsonObject();
    }

    JsonArray panels() {
        if (!comic().has("panels")) tree.put(Form.row(tree, path), "panels", new JsonArray());
        return comic().getAsJsonArray("panels");
    }

    String at() {
        return path + ".panels[" + picked + "]";
    }

    JsonObject panel() {
        return picked < 0 || picked >= panels().size()
                ? null
                : panels().get(picked).getAsJsonObject();
    }

    JsonObject said() {
        JsonObject p = panel();
        return word < 0 || p == null || !(p.get("words") instanceof JsonArray a) || word >= a.size()
                ? null
                : a.get(word).getAsJsonObject();
    }

    static JsonArray words(ComicPage.Cell c) {
        return c.o.get("words") instanceof JsonArray a ? a : new JsonArray();
    }

    String text(JsonObject w) {
        String key = w.get("text").getAsString();
        return tree.text.getOrDefault(key, key);
    }

    void panel(String key, JsonElement value) {
        JsonObject o = panel().deepCopy();
        if (value == null) o.remove(key);
        else o.add(key, value);
        tree.replace(Form.row(tree, at()), o);
        lay();
    }

    static JsonArray two(double a, double b) {
        JsonArray out = new JsonArray();
        out.add(Math.round(a * 100) / 100.0);
        out.add(Math.round(b * 100) / 100.0);
        return out;
    }

    void lay() {
        pages = ComicPage.of(panels());
        int h = height - 86, w = Math.min(width - 60, h * 16 / 9);
        for (ComicPage p : pages) p.layout((width - w) / 2, 26, (width + w) / 2, 26 + h);
        page = Mth.clamp(page, 0, Math.max(0, pages.size() - 1));
    }

    void show(int panel) {
        for (int i = 0; i < pages.size(); i++)
            if (pages.get(i).cells.stream().anyMatch(c -> c.index == panel)) page = i;
    }

    static Component name(String field, String value) {
        return Component.literal(FormWords.brief(
                I18n.get("mce.editor.value." + (field.equals("style") ? "comic_style" : field) + "." + value)));
    }

    static String kind(JsonObject w) {
        return ComicWords.kind(w);
    }

    static String size(JsonObject p) {
        return p.has("size") ? p.get("size").getAsString() : "small";
    }

    // --- what is done with a picture ---

    void more() {
        written();
        JsonArray all = panels();
        tree.add(Form.row(tree, path + ".panels"), new JsonObject());
        pick(all.size() - 1, -1);
        lay();
        show(picked);
    }

    void style() {
        String now = ComicPage.style(comic());
        String next = ComicPage.STYLES.get((ComicPage.STYLES.indexOf(now) + 1) % ComicPage.STYLES.size());
        JsonObject o = comic().deepCopy();
        o.addProperty("style", next);
        tree.replace(Form.row(tree, path), o);
        lay();
        buttons();
    }

    void size() {
        String next = SIZES.get((SIZES.indexOf(size(panel())) + 1) % SIZES.size());
        panel("size", next.equals("small") ? null : new JsonPrimitive(next));
        show(picked);
        buttons();
    }

    /** The picture goes to another place in the row of all of them. */
    void shift(int by) {
        int to = picked + by;
        if (to < 0 || to >= panels().size()) return;
        JsonArray all = panels().deepCopy();
        JsonElement one = all.remove(picked);
        JsonArray out = new JsonArray();
        for (int i = 0; i <= all.size(); i++) {
            if (i == to) out.add(one);
            if (i < all.size()) out.add(all.get(i));
        }
        tree.replace(Form.row(tree, path + ".panels"), out);
        picked = to;
        lay();
        show(to);
    }

    void drop() {
        if (said() != null) {
            tree.remove(Form.row(tree, at() + ".words[" + word + "]"));
            words.setValue("");
            pick(picked, -1);
        } else if (panel() != null) {
            tree.remove(Form.row(tree, at()));
            pick(-1, -1);
        }
        lay();
    }

    ComicPage.Cell cell() {
        for (ComicPage p : pages) for (ComicPage.Cell c : p.cells) if (c.index == picked) return c;
        return null;
    }

    void take() {
        ComicPage.Cell c = cell();
        double shape = (c.right() - c.left()) / (double) (c.y1 - c.y0);
        int of = picked;
        session.frames.begin(this, shape, png -> send(of, "shot", png));
    }

    void file() {
        int of = picked;
        FileWindow.ask("mce.editor.comic.file", "PNG, JPG", LookTake.PICTURES, all -> bring(of, all), () -> {});
    }

    void bring(int of, List<Path> all) {
        if (all.isEmpty() || of < 0) return;
        try {
            send(
                    of,
                    LookTake.name(all.get(0)).replaceAll("\\.[a-z]+$", "").replaceAll("[^a-z0-9_]", "_"),
                    ComicFiles.small(all.get(0)));
        } catch (IOException | RuntimeException e) {
            message = "! " + I18n.get("mce.editor.effect.bad");
        }
    }

    void send(int of, String name, byte[] png) {
        waits = of;
        session.picture(tree.ns, name, png, true);
        message = I18n.get("mce.editor.saving");
    }

    void answer(JsonObject r) {
        if (!r.has("picture") || waits < 0) {
            message = saver.result(r);
            return;
        }
        int was = picked;
        picked = waits;
        waits = -1;
        if (panel() != null) panel("picture", new JsonPrimitive(r.get("picture").getAsString()));
        picked = was;
        session.request("list", "", "");
        message = "";
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        bring(picked, files);
    }

    // --- words ---

    void say(double x, double y) {
        JsonObject p = panel();
        if (!p.has("words")) tree.put(Form.row(tree, at()), "words", new JsonArray());
        JsonArray all = panel().getAsJsonArray("words");
        JsonObject made =
                Pieces.make(ComicPieces.WORDS.get(0), tree, session.known, all).getAsJsonObject();
        made.add("at", two(x, y));
        made.add("to", two(Mth.lerp(0.6, x, 0.5), Math.min(0.9, y + 0.35)));
        tree.add(Form.row(tree, at() + ".words"), made);
        lay();
        pick(picked, all.size() - 1);
        writes = true;
    }

    void kind(int by) {
        written();
        String next = KINDS.get(Math.floorMod(KINDS.indexOf(kind(said())) + by, KINDS.size()));
        JsonObject o = said().deepCopy();
        o.addProperty("kind", next);
        tree.replace(Form.row(tree, at() + ".words[" + word + "]"), o);
        lay();
        buttons();
    }

    void pick(int panel, int one) {
        written();
        picked = panel;
        word = one;
        JsonObject w = said();
        String now = w == null ? "" : text(w);
        words.setValue(now.equals("...") ? "" : now);
        words.moveCursorToStart(false);
        words.setHint(Component.translatable("mce.editor.key.text"));
        setFocused(null);
        words.setFocused(false);
        buttons();
    }

    void written() {
        if (said() == null || words.getValue().isBlank()) return;
        DocTree.Row r = Form.row(tree, at() + ".words[" + word + "].text");
        if (!words.getValue().equals(tree.editText(r)))
            tree.set(r, words.getValue().strip());
    }

    @Override
    public void tick() {
        if (!writes) return;
        writes = false;
        setFocused(words);
        words.setFocused(true);
    }

    /** The buttons for what is picked. */
    abstract void buttons();
}
