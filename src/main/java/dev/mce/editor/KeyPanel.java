package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.play.ByHand;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

/**
 * What the picked key does, in plain words (D49): numbers to pull or type, switches, lists to pick from.
 * It is made from the same table of fields as the tree, so every kind of key has it.
 */
final class KeyPanel {
    static final int WIDTH = 170;
    static final int ROW = 14, VALUE = 90;
    private static final String MORE = KeyLines.MORE; // the line that offers all fields that are not set

    final DocTree tree;
    final Suggest.Known known;
    private final FormValues names;
    final SuggestBox box;
    final Runnable changed;
    private final Retie retie;
    private List<KeyLine> lines = List.of();
    String path = "";
    JsonObject key;
    private List<Piece> offered = List.of(); // fields of the key itself that are not set
    private JsonObject lamp; // the light of the thing, if it shines
    int left;
    private int top, bottom, first;
    private boolean folded, moved, wholeOpen;
    // a number that is pulled, or a value that is typed
    private KeyLine held;
    private int axis;
    private double from, start;
    private String typed; // null: not typing
    private String wanted; // the field to ask about as soon as the picked key is shown
    Runnable all = () -> {};
    /** For the marks in the head; null where that is not for here. */
    Runnable twice, remove;
    /** Offers actions and gives the chosen one; null where there are none. */
    Consumer<Consumer<Piece>> actions;
    /** Lets the author walk a way for an object. */
    BiConsumer<JsonObject, Consumer<JsonArray>> walk;
    /** Puts somebody to the block they lean on. */
    Consumer<JsonObject> lean;
    /** Lets the author mark a place of the world. */
    BiConsumer<JsonObject, Consumer<String>> place;

    KeyPanel(DocTree tree, Suggest.Known known, SuggestBox box, Runnable changed, Retie retie) {
        this.retie = retie;
        this.tree = tree;
        this.known = known;
        names = new FormValues(tree, known);
        this.box = box;
        this.changed = changed;
    }

    /** What a new key is about is asked right away. */
    void ask(String field) {
        wanted = field;
    }

    /** {@code key} is null when nothing is picked. */
    void layout(int width, int top, int bottom, JsonObject key, String path) {
        this.top = top;
        this.bottom = top;
        if (key != this.key || !path.equals(this.path)) {
            typed = null;
            if (!path.equals(this.path)) first = 0;
        }
        this.key = key;
        this.path = path;
        left = width - WIDTH - 3;
        lines = new ArrayList<>();
        if (key == null) return;
        lamp = LampFields.of(tree, path);
        offered = KeyLines.own(lines, tree, key, path, kind(), lamp);
        if (key.has("do")) KeyLines.actions(lines, tree, key, path, 0);
        if (!path.isEmpty()) lines.add(new KeyLine(KeyLines.ALL, new JsonPrimitive(""), false, false, key, path, 0));
        int rows = folded() ? 0 : Math.max(0, Math.min(lines.size(), (bottom - top - 22) / ROW));
        first = Math.clamp(first, 0, Math.max(0, lines.size() - rows));
        this.bottom = top + 18 + rows * ROW + (rows > 0 ? 4 : 0);
        if (wanted != null)
            lines.stream().filter(l -> l.name().equals(wanted)).findFirst().ifPresent(this::values);
        wanted = null;
    }

    int bottom() {
        return bottom;
    }

    boolean over(double mx, double my) {
        return key != null && mx >= left && mx < left + WIDTH && my >= top && my < bottom;
    }

    private KeyLine at(double my) {
        int i = (int) Math.floor((my - top - 18) / ROW) + first;
        return my >= top + 18 && my < bottom - 4 && i < lines.size() ? lines.get(i) : null;
    }

    /** Whole ticks are shown in seconds; a control counts its {@code time} so too, the world its hour. */
    private boolean seconds(String name) {
        return KeyLine.TICKS.contains(name) || name.equals("time") && kind().equals("control");
    }

    private String kind() {
        return path.isEmpty()
                ? "scene"
                : path.startsWith("events")
                        ? "anim_event"
                        : key.has("action") ? key.get("action").getAsString() : ScenePieces.trackType(tree, path);
    }

    boolean click(double mx, double my) {
        enter();
        if (!over(mx, my)) return false;
        if (my < top + 18) {
            int at = path.startsWith("tracks") && remove != null ? (left + WIDTH - 1 - (int) mx) / 14 : 0;
            if (at == 1) remove.run();
            else if (at == 2) twice.run();
            else if (path.isEmpty()) wholeOpen = !wholeOpen;
            else folded = !folded;
            return true;
        }
        KeyLine l = at(my);
        if (l == null) return true;
        if (l.there() && l.extra() && mx >= left + WIDTH - 14) {
            if (l.name().equals(KeyLines.HEAD)) take(l);
            else put(l, null);
        } else if (KeyAdds.pencil(this, l, mx)) {
            KeyAdds.own(this, l);
        } else if (l.flag()) {
            put(l, new JsonPrimitive(!l.value().getAsBoolean()));
        } else if (l.name().equals(MORE)) {
            KeyAdds.more(this, l, l.of() == key ? offered : KeyLines.offered(tree, l.of(), l.path()));
        } else if (l.name().equals(KeyLines.ALL)) {
            all.run();
        } else if (l.name().startsWith("#")) {
            KeyAdds.press(this, l);
        } else if (l.number()) {
            held = l;
            axis = l.value().isJsonArray() ? cell(l, mx) : -1;
            from = mx;
            start = l.number(axis);
            moved = false;
        } else {
            if (values(l)) return true;
            held = l;
            axis = -1;
            typed = l.words()
                    ? tree.text.getOrDefault(l.value().getAsString(), "").replace("...", "")
                    : l.value().getAsString();
        }
        return true;
    }

    /** Offers what it may be; false when it is free to write. */
    boolean values(KeyLine l) {
        if (l.name().equals(KeyLines.VIEW)) {
            box.open(CameraView.all(tree), o -> {
                tree.history.remember(tree);
                CameraView.set(key, o.value());
                changed.run();
            });
            return true;
        }
        if (ByHand.open(l.name(), a -> put(l, a))) return true;
        List<Suggest.Option> all = new java.util.ArrayList<>(Suggest.values(tree, row(l), known));
        String source = Suggest.source(tree, row(l));
        if (source.equals("sound")) {
            known.sound(box, all, id -> put(l, new JsonPrimitive(id)));
            return true;
        }
        if (source.equals("style")) {
            StyleScreen.ask("", id -> put(l, new JsonPrimitive(id)));
            return true;
        }
        if (source.equals("animation")) return KeyAdds.move(this, l, all);
        PlaceBox.offer(tree, row(l), all);
        if (all.isEmpty()) return false;
        if (place != null && source.equals("build")) {
            box.open(all, o -> {
                if (o.value().equals(FormEdit.NEW)) place.accept(l.of(), id -> put(l, new JsonPrimitive(id)));
                else put(l, new JsonPrimitive(o.value()));
            });
            return true;
        }
        box.open(
                EditorText.named(l.name(), all),
                o -> put(l, new JsonPrimitive(NewVariable.take(o.value(), NewVariable.type(tree, row(l)), known))));
        box.free(l.name().equals("color"));
        if (source.equals("variable")) NewVariable.offer(box, tree.ns);
        else if (Suggest.SEEN.contains(l.name())) seen(l.name());
        return true;
    }

    /** What is pointed at in the list shows in the picture at once (D60). */
    private void seen(String name) {
        JsonElement was = key.get(name);
        box.tries(o -> {
            if (o != null) key.addProperty(name, o.value());
            else if (was == null) key.remove(name);
            else key.add(name, was);
            changed.run();
        });
    }

    /** Takes an action away. */
    private void take(KeyLine head) {
        tree.history.remember(tree);
        KeyLines.remove(head, key);
        changed.run();
    }

    DocTree.Row row(KeyLine l) {
        return new DocTree.Row(l.path() + "." + l.name(), 1, l.value(), l.of(), l.name(), -1);
    }

    private int cell(KeyLine l, double mx) {
        int n = l.value().getAsJsonArray().size(), w = (VALUE - 12) / n;
        return Math.clamp((int) ((mx - (left + WIDTH - VALUE - 4)) / w), 0, n - 1);
    }

    /** {@code v} is null to take the field away. */
    void put(KeyLine l, JsonElement v) {
        String name = l.name();
        if (l.of() == key && kind().equals("prop") && Retie.about(name)) {
            retie.set(path, key, name, v);
            return;
        }
        tree.history.remember(tree);
        if (v == null) l.of().remove(name);
        else l.of().add(name, v);
        changed.run();
    }

    private void set(double to) {
        boolean whole = seconds(held.name()) || held.whole();
        double v = whole ? Math.max(seconds(held.name()) ? 0 : -1e6, Math.round(to)) : Math.round(to * 100) / 100.0;
        if (lamp != null && !whole) v = LampFields.limit(held.name(), v);
        JsonPrimitive n = whole ? new JsonPrimitive((int) v) : new JsonPrimitive(v);
        if (axis < 0) {
            if (held.of() == lamp && LampFields.gone(held.name(), v)) lamp.remove(held.name());
            else held.of().add(held.name(), n);
        } else {
            JsonArray a = held.of().getAsJsonArray(held.name()).deepCopy();
            a.set(axis, new JsonPrimitive(v));
            held.of().add(held.name(), a);
        }
        changed.run();
    }

    boolean drag(double mx) {
        if (held == null || typed != null) return false;
        if (!moved && Math.abs(mx - from) < 2) return true;
        if (!moved) tree.history.remember(tree);
        moved = true;
        double step = seconds(held.name())
                ? 1
                : held.whole() || held.name().matches("rot|cone")
                        ? 0.5
                        : held.name().equals("range") ? 0.1 : 0.02;
        set(start + (mx - from) * step * (Mods.shift() ? 0.1 : 1));
        return true;
    }

    void release() {
        if (held == null || typed != null) return;
        if (moved) held = null;
        else typed = ""; // a click without pulling is for typing
    }

    boolean scroll(double mx, double my, int by) {
        if (!over(mx, my)) return false;
        first += by;
        return true;
    }

    /** The whole scene is folded until somebody opens it, a key is open. */
    boolean folded() {
        return path.isEmpty() ? !wholeOpen : folded;
    }

    boolean typing() {
        return typed != null;
    }

    boolean type(char c) {
        if (typed == null) return false;
        if (typed.length() < 300) typed += c;
        return true;
    }

    boolean key(int code) {
        if (typed == null) return false;
        switch (code) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> enter();
            case GLFW.GLFW_KEY_ESCAPE -> stop();
            case GLFW.GLFW_KEY_BACKSPACE -> typed = typed.substring(0, Math.max(0, typed.length() - 1));
            default -> {}
        }
        return true;
    }

    private void stop() {
        typed = null;
        held = null;
    }

    private void enter() {
        if (typed == null) return;
        String text = typed.strip();
        KeyLine l = held;
        if (!text.isEmpty() && key != null) {
            if (!l.number()) {
                if (l.words()) {
                    tree.history.remember(tree);
                    tree.text.put(l.value().getAsString(), text);
                    tree.changedText.add(l.value().getAsString());
                    tree.dirty = true;
                } else if (!text.equals(l.value().getAsString())) put(l, new JsonPrimitive(text));
            } else if (text.matches("-?\\d*[.,]?\\d+")) {
                tree.history.remember(tree);
                set(Double.parseDouble(text.replace(',', '.')) * (seconds(l.name()) ? 20 : 1));
            }
        }
        stop();
    }

    // --- drawing ---

    String kind(KeyLine l) {
        if (l.of() == key || l.of() == lamp) return kind();
        if (l.of().has("type")) return "action:" + l.of().get("type").getAsString();
        return Pieces.context(tree, l.path(), l.of());
    }

    private String title() {
        if (lamp != null) return I18n.get("mce.editor.thing.light");
        String kind = kind(), own = "mce.editor.key." + kind, piece = "mce.editor.piece." + kind;
        String words = I18n.exists(own) ? I18n.get(own) : I18n.exists(piece) ? I18n.get(piece) : kind;
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (key == null) return;
        Ui.panel(g, left, top, left + WIDTH, bottom);
        boolean mine = over(mx, my);
        boolean both = path.startsWith("tracks") && remove != null;
        int on = mine && my < top + 18 ? (left + WIDTH - 1 - (int) mx) / 14 : -1;
        KeyPaint.head(g, font, title(), left, top, WIDTH, both, folded(), on);
        KeyLine hot = mine ? at(my) : null;
        for (int i = first; i < lines.size(); i++) {
            int y = top + 18 + (i - first) * ROW;
            if (y + ROW > bottom - 3) break;
            line(g, font, lines.get(i), y, lines.get(i) == hot);
            KeyAdds.pencil(this, g, font, lines.get(i), y, lines.get(i) == hot ? mx : -1);
        }
    }

    private void line(GuiGraphics g, Font font, KeyLine l, int y, boolean hot) {
        boolean light = lamp != null && (l.of() == lamp || LampFields.timed(l.name()));
        String name = l.name().startsWith("#") || l.name().equals(MORE)
                ? ""
                : light ? FormWords.field("light", l.name()) : FormWords.field(kind(l), l.name());
        boolean mine = typed != null && held != null && held.name().equals(l.name()) && held.of() == l.of();
        KeyPaint.line(
                g,
                font,
                l,
                name,
                i -> mine && axis == i ? typed + "_" : text(l, i),
                mine ? axis : -2,
                left,
                y,
                hot,
                lamp);
    }

    private String text(KeyLine l, int axis) {
        if (l.words()) return tree.text.getOrDefault(l.value().getAsString(), "");
        String source = l.number() ? "" : Suggest.source(tree, row(l));
        return source.isEmpty() || !l.value().isJsonPrimitive()
                ? KeyPaint.text(l, axis, seconds(l.name()))
                : names.name(source, l.value().getAsString());
    }
}
