package dev.mce.editor;

import dev.mce.client.play.ByHand;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiField;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.FormattedText;
import org.lwjgl.glfw.GLFW;

/**
 * The form of a document in a part of a screen (D53): values are changed in their own line, ids are
 * picked from a list, the rest is offered under each part. {@link Form} says which lines there are.
 */
final class FormView {
    static final int ROW = 14, LINE = 10, WORDS = 7;

    final Font font;
    private final EditorSession session;
    final DocTree tree;
    final FormValues values;
    private final FormEdit edits;
    private final Consumer<Suggest.Link> follow;
    private final FormPaint paint = new FormPaint(this);
    final SuggestBox box = new SuggestBox();

    /** Which part of the document is shown, "" for all of it. */
    String root = "";

    int left, top, right, bottom;
    private int scroll, height;
    private List<Form.Line> lines = List.of();
    private int middle = 70; // where the values begin; names deep inside get more room, up to a half

    private final Map<String, Integer> places = new HashMap<>(); // where each line begins
    private AbstractWidget field;
    private Form.Line typing;
    private String original = "";
    private String wanted; // a line to come to
    private boolean write;
    /** The line under the mouse. */
    DocTree.Row hot;
    /** Opens a part in a window of its own; null in such a window. */
    final Consumer<String> open;

    final FormShow shows;
    final SpotEdit spots;
    final FormIcons icons = new FormIcons(this);

    FormView(Font font, EditorSession session, DocTree tree, Consumer<Suggest.Link> follow, Consumer<String> open) {
        this.open = open;
        this.font = font;
        this.session = session;
        this.tree = tree;
        this.follow = follow;
        shows = new FormShow(tree);
        spots = new SpotEdit(session, tree);
        values = new FormValues(tree, session.known);
        edits = new FormEdit(tree, session.known);
    }

    void place(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    /** Comes to a line, unfolding what it is in; {@code write} to change it at once. */
    void reveal(String path, boolean write) {
        tree.collapsed.removeIf(path::startsWith);
        wanted = path;
        this.write = write;
    }

    boolean over(double mx, double my) {
        return mx >= left && mx < right && my >= top && my < bottom;
    }

    /** Something is being written. */
    boolean busy() {
        return field != null || box.visible();
    }

    // --- lines ---

    int middle() {
        return left + middle;
    }

    private int tall(Form.Line l) {
        if (!Form.wordy(l) && l.sort() != Form.Sort.IF) return ROW;
        String s = l == typing && field instanceof WordsBox w ? w.getValue() + "_" : paint.shown(l);
        int n = font.split(FormattedText.of(s), right - 44 - middle()).size();
        return ROW + (Math.clamp(n, 1, WORDS) - 1) * LINE;
    }

    private void layout() {
        String now = typing == null ? null : typing.row().path();
        lines = Form.of(tree, root);
        int wide = right - left;
        middle = Math.clamp(wide * 2 / 5, 70, 170);
        for (Form.Line l : lines)
            if (l.sort() == Form.Sort.FIELD && l.depth() > 2)
                middle = Math.max(middle, Math.min(wide / 2, 22 + l.depth() * 10 + font.width(l.label())));
        typing = null;
        places.clear();
        for (Form.Line l : lines)
            if (l.sort() == Form.Sort.FIELD && l.row().path().equals(now)) typing = l;
        if (typing == null && field != null) stop();
        int y = 0;
        for (Form.Line l : lines) {
            places.put(id(l), y);
            y += tall(l);
        }
        height = y;
        if (wanted != null) come();
        scroll = Math.clamp(scroll, 0, Math.max(0, height - room()));
    }

    private int room() {
        return bottom - top - 8;
    }

    private static String id(Form.Line l) {
        return l.sort().ordinal() + l.row().path();
    }

    private int y(Form.Line l) {
        return top + 4 + places.get(id(l)) - scroll;
    }

    private void come() {
        String path = wanted;
        wanted = null;
        Form.Line at = null;
        for (Form.Line l : lines) if (at == null && l.row().path().equals(path)) at = l;
        if (at == null) return;
        int y = places.get(id(at));
        if (y < scroll || y + 4 * ROW > scroll + room()) scroll = Math.max(0, y - room() / 3);
        scroll = Math.clamp(scroll, 0, Math.max(0, height - room()));
        if (!write) return;
        // the first thing of a new part that waits for the author
        if (at.sort() != Form.Sort.FIELD) {
            for (Form.Line l : lines.reversed())
                if (l.row().path().startsWith(path + ".") && l.sort() == Form.Sort.FIELD && !Form.flag(l)) at = l;
        }
        if (at.sort() == Form.Sort.FIELD && !Form.flag(at)) change(at, middle() + 4, y(at) + ROW);
        if (field instanceof WordsBox w) w.whole();
    }

    private Form.Line at(double my) {
        for (Form.Line l : lines) if (my >= y(l) - 1 && my < y(l) - 1 + tall(l)) return l;
        return null;
    }

    // --- the mouse ---

    boolean click(double mx, double my) {
        if (box.visible() && field == null) return box.click(mx, my) || over(mx, my);
        if (box.inside(mx, my)) {
            Suggest.Option o = box.at(my);
            if (o != null) take(o.value());
            return true;
        }
        if (field != null && field.isMouseOver(mx, my)) return field.mouseClicked(mx, my, 0);
        enter();
        if (!over(mx, my)) return false;
        layout();
        Form.Line l = at(my);
        if (l == null) return true;
        FormIcons.Does does = icons.at(l, mx);
        if (does == null) {
            act(l, mx, my);
            return true;
        }
        switch (does) {
            case WINDOW -> open.accept(l.row().path());
            case LOOK -> session.trial.begin(tree, l.row().value());
            case UP -> tree.moveUp(l.row());
            case OPEN -> OwnCopy.follow(session, tree, link(l), follow, id -> edits.choose(l.row(), id));
            case SHOW -> shown(l).ifPresent(spots::show);
            case REMOVE -> {
                if (l.sort() == Form.Sort.SPOT) spots.clear(l.row());
                else edits.remove(l.row());
            }
        }
        return true;
    }

    /** Where in the world the thing of this line is. */
    Optional<Spots.Spot> shown(Form.Line l) {
        boolean may = l.sort() == Form.Sort.FIELD || l.sort() == Form.Sort.SPOT || l.sort() == Form.Sort.STANDS;
        return may ? spots.spots.of(l.row()) : Optional.empty();
    }

    Suggest.Link link(Form.Line l) {
        return l.sort() == Form.Sort.FIELD ? Suggest.link(tree, l.row()) : null;
    }

    private void act(Form.Line l, double mx, double my) {
        DocTree.Row r = l.row();
        box.near(mx, my);
        Consumer<String> then = path -> reveal(path, true);
        switch (l.sort()) {
            case HEAD, PIECE, IF -> fold(r);
            case FIELD -> {
                if (Form.flag(l)) tree.toggle(r);
                else change(l, mx, my);
            }
            case KIND -> edits.kind(box, r);
            case SPOT -> {
                if (mx >= middle()) spots.ask(box, r);
                else fold(r);
            }
            case STANDS -> spots.stands(box);
            case OFFER ->
                edits.offer(r, now -> change(new Form.Line(Form.Sort.FIELD, now, l.label(), 0, false), mx, my), then);
            case MORE -> edits.more(session, box, r, then);
            case ADD -> edits.add(session, box, r, then);
            case NOT, ANY, AND, SWAP -> edits.condition(l.sort(), session, box, r, then);
        }
    }

    private void fold(DocTree.Row r) {
        if (!tree.collapsed.remove(r.path())) tree.collapsed.add(r.path());
    }

    /** Opens a list for what is picked, a field for what is written. */
    private void change(Form.Line l, double mx, double my) {
        DocTree.Row r = l.row();
        List<Suggest.Option> all = shows.fit(r, edits.values(session, r));
        boolean window = ByHand.open(r.key(), a -> edits.make(r, a))
                || PickWindow.open(tree, r, values.typed(r), v -> edits.choose(r, v));
        if (window || shows.ask(r, all, edits, session, follow)) return;
        box.near(mx, my);
        if (Suggest.source(tree, r).equals("sound")) {
            session.known.sound(box, all, id -> edits.choose(r, id));
            return;
        }
        if (!all.isEmpty() && !DocTree.numbers(r.value())) {
            box.open(EditorText.named(r.key(), all), o -> edits.chosen(session, r, o, follow));
            box.free(Suggest.free(tree, r));
            if (Suggest.source(tree, r).equals("variable")) NewVariable.offer(box, tree.ns);
            return;
        }
        if (!edits.placed(session, box, r, all, () -> write(l, all))) write(l, all);
    }

    private void write(Form.Line l, List<Suggest.Option> all) {
        DocTree.Row r = l.row();
        typing = l;
        original = values.typed(r);
        if (original.equals("...")) original = ""; // nothing written yet
        int room = right - 34 - middle();
        if (Form.wordy(l)) {
            WordsBox w = new WordsBox(font, 0, 0, room, ROW).slots(() -> SlotPick.of(session.known, tree.ns));
            w.setValue(original);
            field = w;
        } else {
            UiField f = new UiField(font, 0, 0, room, 16);
            f.setMaxLength(2000);
            f.setValue(original);
            f.moveCursorToEnd(false);
            f.setHighlightPos(0); // typing replaces, arrows keep it
            field = f;
        }
        field.setFocused(true);
        if (!all.isEmpty()) box.open(all); // places under the hand
    }

    /** The same document in another window. */
    FormView beside() {
        return new FormView(font, session, tree, follow, null);
    }

    /** One more of a list, from outside of the form. */
    void one(String list, double mx, double my, Consumer<String> then) {
        box.near(mx, my);
        edits.add(session, box, Form.row(tree, list), then);
    }

    /** Takes a part away. */
    void take(String path, boolean away) {
        if (away) edits.remove(Form.row(tree, path));
    }

    private void take(String value) {
        edits.choose(typing.row(), value);
        stop();
    }

    boolean scroll(double mx, double my, double by) {
        if (box.scroll(mx, my, -(int) Math.signum(by) * 3)) return true;
        if (!over(mx, my)) return false;
        scroll -= (int) Math.signum(by) * 3 * ROW;
        return true;
    }

    // --- the keyboard ---

    private String typed() {
        return field instanceof WordsBox w ? w.getValue() : ((UiField) field).getValue();
    }

    /** Puts what is written into the document. */
    void enter() {
        if (field == null) return;
        if (!typed().equals(original)) edits.write(typing.row(), typed().strip());
        stop();
    }

    private void stop() {
        field = null;
        typing = null;
        box.close();
    }

    boolean type(char c, int mods) {
        return field != null ? field.charTyped(c, mods) : box.type(c);
    }

    boolean key(int code, int scan, int mods) {
        if (field == null) return box.visible() && box.key(code);
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0, shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        boolean enter = code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER;
        if (code == GLFW.GLFW_KEY_ESCAPE) {
            stop();
        } else if (code == GLFW.GLFW_KEY_TAB || enter && !shift) {
            String from = typing.row().path();
            enter();
            if (!enter) next(from);
        } else if (ctrl && code == GLFW.GLFW_KEY_S) {
            enter();
            return false; // the screen saves
        } else if (ctrl && code == GLFW.GLFW_KEY_Z) {
            stop(); // first the typing goes back
        } else {
            field.keyPressed(code, scan, mods);
        }
        return true;
    }

    /** Tab goes on to the next line that is written, not picked. */
    private void next(String from) {
        layout();
        String to = Form.after(lines, from, r -> edits.values(session, r).isEmpty());
        if (to != null) reveal(to, true);
    }

    // --- the picture ---

    /** The trouble in the line under the mouse, or null. */
    String trouble(double mx, double my) {
        Form.Line l = over(mx, my) ? at(my) : null;
        return l == null ? null : paint.error(l);
    }

    void render(GuiGraphics g, int mx, int my, float partial) {
        layout();
        Ui.panel(g, left, top, right, bottom);
        Form.Line hot = over(mx, my) && !box.inside(mx, my) ? at(my) : null;
        this.hot = hot == null || hot.sort() != Form.Sort.FIELD ? null : hot.row();
        g.enableScissor(left + 1, top + 2, right - 1, bottom - 2);
        for (Form.Line l : lines) {
            int y = y(l), h = tall(l);
            if (y + h > top && y < bottom) paint.line(g, l, y, h, l == hot, l == typing, mx);
        }
        if (field != null) {
            boolean words = field instanceof WordsBox;
            int y = y(typing);
            field.setX(middle() + (words ? 0 : 4));
            field.setY(words ? y - 2 : y + 2);
            if (words) field.setHeight(tall(typing) + 2);
            field.render(g, mx, my, partial);
            box.near(middle() + 100, y + ROW);
        }
        g.disableScissor();
        paint.bar(g, height, room(), scroll);
    }

    /** The open list, over everything else. */
    void renderBox(GuiGraphics g, int mx, int my) {
        box.render(g, font, mx, my, right, bottom);
        if (field instanceof WordsBox w) w.over(g, mx, my);
        Form.Line l = over(mx, my) && !busy() ? at(my) : null;
        FormIcons.Does does = l == null ? null : icons.at(l, mx);
        if (does != null) g.renderTooltip(font, does.words(), mx, my);
        else if (l != null && mx >= middle() && shown(l).isPresent()) spots.tip(g, font, l.row(), mx, my);
        else if (l != null && mx < middle()) paint.words(g, l, mx, my);
    }
}
