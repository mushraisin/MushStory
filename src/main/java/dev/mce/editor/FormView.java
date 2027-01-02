package dev.mce.editor;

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
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.FormattedText;

/**
 * The form of a document in a part of a screen (D53): values are changed in their own line, ids are
 * picked from a list, the rest is offered under each part. {@link Form} says which lines there are.
 */
final class FormView {
    static final int ROW = 14, LINE = 10, WORDS = 7;

    final Font font;
    final EditorSession session;
    final DocTree tree;
    final FormValues values;
    final FormEdit edits;
    final Consumer<Suggest.Link> follow;
    final FormPaint paint = new FormPaint(this);
    final SuggestBox box = new SuggestBox();

    /** Which part of the document is shown, "" for all of it. */
    String root = "";
    /** Of the whole document only these fields, null for all. */
    java.util.Set<String> only;

    int left, top, right, bottom;
    int scroll, height;
    List<Form.Line> lines = List.of();
    private int middle = 70; // where the values begin; names deep inside get more room, up to a half

    private final Map<String, Integer> places = new HashMap<>(); // where each line begins
    AbstractWidget field;
    Form.Line typing;
    String original = "";
    private String wanted; // a line to come to
    private boolean write;
    private int pointerX, pointerY;
    /** The line under the mouse. */
    DocTree.Row hot;
    /** Opens a part in a window of its own; null in such a window. */
    final Consumer<String> open;

    final FormShow shows;
    final SpotEdit spots;
    final FormIcons icons = new FormIcons(this);
    private final FormKeys keys = new FormKeys(this);
    private final FormHand hand = new FormHand(this);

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

    void layout() {
        String now = typing == null ? null : typing.row().path();
        lines = Form.of(tree, root, only);
        int wide = right - left;
        middle = lines.size() == 1 ? 30 + font.width(lines.get(0).label()) : Math.clamp(wide * 2 / 5, 70, 170); // a page of a note needs the room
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

    int room() {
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
        // the settings of one card show only what is in it, without a line for itself
        for (Form.Line l : lines) if (at == null && l.sort() == Form.Sort.FIELD && !Form.flag(l) && l.row().path().startsWith(path + ".")) at = l;
        if (at == null) return;
        // the first thing of a new part that waits for the author
        if (write && at.sort() != Form.Sort.FIELD) {
            for (Form.Line l : lines.reversed())
                if ((l.row().path().startsWith(path + ".") || l.row().path().equals(path + "[0]")) && l.sort() == Form.Sort.FIELD && !Form.flag(l)) at = l;
        }
        int y = places.get(id(at));
        if (y < scroll || y + 4 * ROW > scroll + room()) scroll = Math.max(0, y - room() / 3);
        scroll = Math.clamp(scroll, 0, Math.max(0, height - room()));
        if (!write) return;
        if (at.sort() == Form.Sort.FIELD && !Form.flag(at)) hand.change(at, middle() + 4, y(at) + ROW);
        if (field instanceof WordsBox w) w.whole();
    }

    /** The value of the line with this name, for {@link dev.mce.client.selftest.Told}; the list is turned to it. */
    Optional<ScreenRectangle> told(String words) {
        for (Form.Line l : lines) {
            if (!l.label().equalsIgnoreCase(words)) continue;
            int at = places.get(id(l));
            if (at < scroll || at + tall(l) > scroll + room()) scroll = Math.clamp(at - room() / 3, 0, Math.max(0, height - room()));
            return Optional.of(new ScreenRectangle(middle() + 4, y(l), 20, tall(l) - 1));
        }
        return Optional.empty();
    }

    private Form.Line at(double my) {
        for (Form.Line l : lines) if (my >= y(l) - 1 && my < y(l) - 1 + tall(l)) return l;
        return null;
    }

    /** A character that stands nowhere is put into the world right away, another one is asked about. */
    void stand(int x, int y) {
        box.near(x, y);
        spots.stand(box);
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
            hand.act(l, mx, my);
            return true;
        }
        switch (does) {
            case WINDOW -> open.accept(l.row().path());
            case LOOK -> session.trial.begin(tree, l.row().value());
            case UP -> tree.moveUp(l.row());
            case OPEN -> OwnCopy.follow(session, tree, link(l), follow, id -> edits.choose(l.row(), id));
            case SHOW -> shown(l).ifPresent(spots::show);
            case COPY -> copy(l);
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

    /** The same document in another window. */
    FormView beside() {
        return new FormView(font, session, tree, follow, null);
    }

    /** One more of a list, from outside of the form. */
    void one(String list, double mx, double my, Consumer<String> then) {
        box.near(mx, my);
        edits.add(session, box, Form.row(tree, list), then);
    }

    /** The same as a click on the value of a line. */
    void press(String path, double mx, double my) {
        layout();
        for (Form.Line l : lines)
            if (l.row().path().equals(path)) {
                hand.act(l, Math.max(mx, middle() + 1), my);
                return;
            }
    }

    /** One of the things known is picked for a value that has no line here. */
    void pick(DocTree.Row r, double mx, double my) {
        hand.change(new Form.Line(Form.Sort.FIELD, r, "", 0, false), mx, my);
    }

    /** One more of a list that may not be there yet: nothing is written until it is chosen which. */
    void more(String list, double mx, double my, Consumer<String> then) {
        box.near(mx, my);
        if (Form.row(tree, list) != null) {
            edits.add(session, box, Form.row(tree, list), then);
            return;
        }
        var all = Pieces.elements(tree, list);
        if (all.size() == 1) put(list, all.get(0), then);
        else box.open(FormEdit.asked(all), o -> all.stream()
                .filter(p -> p.label().equals(o.value()))
                .findFirst()
                .ifPresent(p -> put(list, p, then)));
    }

    /** The same as the line "More settings" and as one of the main things that is not set. */
    void put(String list, Piece p, Consumer<String> then) {
        if (Form.row(tree, list) == null) tree.put(tree.root(), list, new com.google.gson.JsonArray());
        edits.element(Form.row(tree, list), p, then);
    }

    /** What is being written now for this key of a text, or null. */
    String written(String key) {
        boolean now = typing != null && field != null && typing.row().value().isJsonPrimitive() && typing.row().value().getAsString().equals(key);
        return now ? typed() : null;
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
        if (field == null && Screen.hasShiftDown() && nudged(my, (int) Math.signum(by))) return true;
        scroll -= (int) Math.signum(by) * 3 * ROW;
        return true;
    }

    void find() {
        keys.find();
    }

    void copy(Form.Line l) {
        String path = tree.duplicate(l.row());
        if (path != null) reveal(path, false);
    }

    private boolean nudged(double my, int dir) {
        layout();
        return FormKeys.nudge(tree, at(my), dir);
    }

    // --- the keyboard ---

    boolean key(int code, int scan, int mods) {
        return keys.key(code, scan, mods);
    }

    private String typed() {
        return field instanceof WordsBox w ? w.getValue() : ((UiField) field).getValue();
    }

    /** Puts what is written into the document. */
    void enter() {
        if (field == null) return;
        if (!typed().equals(original)) edits.write(typing.row(), typed().strip());
        stop();
    }

    void stop() {
        field = null;
        typing = null;
        box.close();
    }

    boolean type(char c, int mods) {
        return field != null ? field.charTyped(c, mods) : box.type(c);
    }

    /** The line the mouse is on now, or null. */
    Form.Line under() {
        if (!over(pointerX, pointerY)) return null;
        layout();
        return at(pointerY);
    }

    boolean scrollBy(int by) {
        layout();
        scroll = Math.clamp(scroll + by, 0, Math.max(0, height - room()));
        return true;
    }

    // --- the picture ---

    /** The trouble in the line under the mouse, or null. */
    String trouble(double mx, double my) {
        Form.Line l = over(mx, my) ? at(my) : null;
        return l == null ? null : paint.error(l);
    }

    void render(GuiGraphics g, int mx, int my, float partial) {
        pointerX = mx;
        pointerY = my;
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
        if (field instanceof WordsBox w && field.getY() > top - ROW && field.getY() + field.getHeight() < bottom + 4) w.over(g, mx, my); // not when it is scrolled away
        Form.Line l = over(mx, my) && !busy() ? at(my) : null;
        FormIcons.Does does = l == null ? null : icons.at(l, mx);
        if (does != null) g.renderTooltip(font, does.words(), mx, my);
        else if (l != null && mx >= middle() && shown(l).isPresent()) spots.tip(g, font, l.row(), mx, my);
        else if (l != null && mx < middle()) paint.words(g, l, mx, my);
    }
}
