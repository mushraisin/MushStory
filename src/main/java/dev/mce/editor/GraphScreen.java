package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * A dialogue on a canvas (D32): drag boxes, pull arrows from their right side to other boxes, or to
 * an empty place to make a new node there. Words are written in the line below.
 */
final class GraphScreen extends Screen {
    private static final int NONE = -1;

    private final DocumentScreen back;
    private final EditorSession session;
    final DocTree tree;
    private final Saver saver;
    private final DialogueGraph graph;
    private final History history;
    private final SuggestBox box = new SuggestBox();
    private GraphView view;
    private SceneWords words;
    private UiButton test;
    /** The fields of the picked node, at the right. */
    private FormView form;

    private final Canvas canvas = new Canvas();
    private boolean placed;
    /** Opened from the list of documents, so it goes back there. */
    private final boolean direct;

    private String message = "";

    private int selected = NONE;
    private final String locale;
    /** The option or case that is picked inside the node, or the node itself. */
    private JsonObject part;

    private GraphView.Box moving;
    private double grabX, grabY;
    private boolean moved, panning;
    private DialogueGraph.Port pulling;
    private final NodeAdds adds;

    GraphScreen(DocumentScreen back, EditorSession session, DocTree tree, String locale, boolean direct) {
        super(Kinds.title(tree, session.known));
        this.back = back;
        this.direct = direct;
        this.session = session;
        this.tree = tree;
        this.history = tree.history;
        this.locale = locale;
        this.saver = new Saver(session, tree, locale);
        this.graph = new DialogueGraph(tree);
        this.adds = new NodeAdds(tree, graph, session);
    }

    @Override
    protected void init() {
        session.listen(l -> {}, d -> Opened.show(this, session, d), r -> message = saver.result(r));
        if (form == null)
            form = new FormView(
                    font,
                    session,
                    tree,
                    to -> back.follow(to),
                    p -> minecraft.setScreen(PartScreen.of(this, session, tree, locale, p, form)));
        form.place(width - Math.min(260, width / 2), 24, width - 4, height - 50);
        view = new GraphView(tree, graph, font, form.values::name);
        view.layout();
        words = new SceneWords(font, tree, 10, height - 43, width - 26 - TalkWay.WIDTH);
        addRenderableWidget(
                TalkWay.button(tree, width - 14 - TalkWay.WIDTH, height - 45, this::change, this::rebuildWidgets));
        addRenderableWidget(words);
        String[] names = {
            "graph.add_node", "graph.start_here", "graph.arrange", "graph.edit_node", "talk.script", "test", "save", "gui.back"
        };
        Runnable[] does = {
            () -> {
                box.near(0, height - 76);
                if (!adds.after(view.boxes().get(from()), part))
                    adds.at(null, canvas.x(width / 2.0), canvas.y(height / 2.0));
                offer();
            },
            this::startHere,
            this::arrange,
            this::fields,
            this::script,
            () -> message = saver.test(from()),
            () -> message = saver.save(),
            this::onClose
        };
        Icon[] icons = {Icon.PLUS, Icon.START, Icon.CHOICE, Icon.PENCIL, Icon.TALK, Icon.PLAY, Icon.SAVE, Icon.BACK};
        int w = (width - 20) / names.length;
        for (int i = 0; i < names.length; i++) {
            String key = names[i].startsWith("gui") ? names[i] : "mce.editor." + names[i];
            UiButton b = new UiButton(Component.translatable(key), 10 + i * w, height - 23, w - 4, 18, does[i]);
            addRenderableWidget(b.icon(icons[i]));
            if (icons[i] == Icon.PLAY) test = b;
        }
        if (!placed) view.home(canvas, width);
        placed = true;
        select(selected, part);
    }

    private void select(int index, JsonObject inside) {
        selected = index >= 0 && index < graph.nodes().size() ? index : NONE;
        part = selected == NONE ? null : inside == null ? graph.node(selected) : inside;
        if (form != null) {
            form.enter();
            form.root = selected == NONE ? "-" : "nodes[" + selected + "]";
        }
        boolean start = from().isEmpty() || from().equals(DialogueGraph.text(tree.doc, "entry"));
        test.setMessage(Component.translatable(start ? "mce.editor.test" : "mce.editor.test_here"));
        JsonObject worded = part;
        if (worded != null && worded.has("prompt") && !worded.has("text")) {
            worded = new JsonObject(); // the question of a choice is edited like any words
            worded.add("text", part.get("prompt"));
        }
        words.show(worded);
    }

    // --- what the buttons do ---

    private void change(Runnable does) {
        history.remember(tree);
        does.run();
        view.layout();
    }

    private void offer() {
        box.open(NodePieces.ALL.stream().map(EditorText::option).toList(), this::add);
    }

    private void add(Suggest.Option o) {
        Piece piece = NodePieces.ALL.stream()
                .filter(p -> EditorText.option(p).equals(o))
                .findFirst()
                .orElseThrow();
        change(() -> {
            int i = adds.add(piece, view.boxes());
            JsonObject node = graph.node(i);
            // a choice is asked for its first option at once
            select(
                    i,
                    node.has("options") ? node.getAsJsonArray("options").get(0).getAsJsonObject() : null);
        });
        adds.which(graph.node(selected), box, this::change);
        if (words.visible) setFocused(words);
        // the fields beside must not cover what has just come
        double over = canvas.x(width - Math.min(260, width / 2) - 14) - adds.x() - GraphView.WIDTH;
        if (over < 0) canvas.shift(over);
    }

    private void startHere() {
        if (selected == NONE) return;
        change(() -> tree.doc.addProperty("entry", DialogueGraph.text(graph.node(selected), "id")));
    }

    private void arrange() {
        change(graph::forgetPlaces);
        view.home(canvas, width);
    }

    /** The node with all its fields in the tree of the document. */
    private void fields() {
        if (selected != NONE) back.reveal("nodes[" + selected + "]");
        minecraft.setScreen(back);
    }

    /** The same talk as a page of lines. */
    private void script() {
        form.enter();
        minecraft.setScreen(new TalkScreen(back, session, tree, locale, direct));
    }

    private void remove() {
        if (selected == NONE) return;
        JsonObject node = graph.node(selected), row = part;
        change(() -> {
            boolean option = row != node && row != null;
            JsonArray list = !option ? null : node.getAsJsonArray(node.has("options") ? "options" : "cases");
            if (!option) graph.remove(selected);
            else if (list.size() > 1) list.remove(row);
            select(option ? selected : NONE, null);
        });
    }

    /** One more option of a choice or case of a branch. */
    private void grow(GraphView.Box b) {
        change(() -> select(b.index(), graph.grow(session.known, b.index())));
        if (words.visible) setFocused(words);
    }

    /** A test begins with the chosen node. */
    private String from() {
        return selected == NONE ? "" : DialogueGraph.text(graph.node(selected), "id");
    }

    // --- mouse and keys ---

    private boolean onCanvas(double my) {
        return my > 22 && my < height - 48;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (shown() && (form.busy() || form.over(mx, my)) && form.click(mx, my)) return true;
        if (box.inside(mx, my)) {
            return box.click(mx, my);
        }
        box.close();
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        words.setFocused(false);
        if (!onCanvas(my)) return false;
        double x = canvas.x(mx), y = canvas.y(my);
        GraphView.Dot dot = view.dot(x, y);
        if (dot != null && button == 0) {
            pulling = dot.port();
            return true;
        }
        GraphView.Box b = button == 0 ? view.at(x, y) : null;
        if (b == null) {
            panning = true;
            if (button == 0) select(NONE, null);
            return true;
        }
        if (GraphView.onPlus(b, y)) {
            grow(b);
            return true;
        }
        GraphView.Dot row = GraphView.rowAt(b, y);
        select(b.index(), row == null ? null : row.port().holder());
        moving = b;
        moved = false;
        grabX = x - b.x();
        grabY = y - b.y();
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (panning) {
            canvas.drag(dx, dy);
        } else if (moving != null) {
            int x = (int) Math.round(canvas.x(mx) - grabX), y = (int) Math.round(canvas.y(my) - grabY);
            if (!moved && Math.abs(x - moving.x()) + Math.abs(y - moving.y()) < 4) return true;
            if (!moved) {
                history.remember(tree);
                view.boxes().values().forEach(b -> graph.place(b.id(), b.x(), b.y())); // the rest stays
            }
            moved = true;
            graph.place(moving.id(), x, y);
            view.layout();
        } else if (pulling == null) {
            return super.mouseDragged(mx, my, button, dx, dy);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        DialogueGraph.Port from = pulling;
        boolean click = moving != null && !moved;
        panning = false;
        pulling = null;
        moving = null;
        if (from != null && onCanvas(my)) {
            GraphView.Box to = view.at(canvas.x(mx), canvas.y(my));
            if (to != null && view.dot(canvas.x(mx), canvas.y(my)) == null) change(() -> graph.connect(from, to.id()));
            else if (to == null) {
                box.near(mx, my);
                adds.at(from, canvas.x(mx), canvas.y(my));
                offer();
            }
        }
        return click || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (box.scroll(mx, my, -(int) Math.signum(dy) * 3)) return true;
        if (shown() && form.scroll(mx, my, dy)) return true;
        canvas.zoom(mx, my, dy > 0);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (shown() && form.key(key, scan, mods)) return true;
        if (ctrl && key == GLFW.GLFW_KEY_S) {
            message = saver.save();
            return true;
        }
        if (box.key(key)) return true;
        if (words.isFocused() && words.visible) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                words.setFocused(false);
                setFocused(null);
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        if (history.key(tree, key, mods)) {
            select(NONE, null);
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE) {
            remove();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // --- picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        view.layout();
        canvas.draw(g, 22, height - 48, () -> view.render(g, selected, part, pulling, canvas.x(mx), canvas.y(my)));
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        g.fill(0, 0, width, 22, Ui.deep(0xE0));
        g.fill(0, height - 48, width, height, Ui.deep(0xE0));
        dev.mce.client.ui.Deco.title(g, font, Kinds.title(tree, session.known).getString() + (tree.dirty ? " *" : ""), 10, 7);
        String error = selected == NONE ? null : view.words.error(selected), said = error != null ? "! " + error : message;
        String note = Ui.fit(font, said, width / 2);
        g.drawString(
                font,
                note,
                width - 20 - Help.room(font) - font.width(note),
                7,
                note.startsWith("!") ? Ui.red() : Ui.soft());
        for (var r : renderables) r.render(g, mx, my, partial);
        if (shown()) {
            form.render(g, mx, my, partial);
            form.renderBox(g, mx, my);
        }
        String hint = Ui.fit(font, I18n.get("mce.editor.graph.hint"), width - 34 - TalkWay.WIDTH);
        if (!words.visible) g.drawString(font, hint, 10, height - 38, Ui.muted());
        else words.hint(g);
        box.render(g, font, mx, my, width - 10, height - 50);
        g.pose().popPose();
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (box.type(c) || shown() && form.type(c, mods) || super.charTyped(c, mods)) return true;
        if (selected != NONE && words.over(c)) setFocused(words);
        return words.isFocused() && words.charTyped(c, mods);
    }

    /** The fields of a node beside the canvas. */
    private boolean shown() {
        return form != null && selected != NONE;
    }

    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> files) {
        JsonObject node = selected == NONE ? new JsonObject() : graph.node(selected);
        if (SoundPick.is(files)) message = SoundPick.voice(session, files, node, this::change);
    }

    @Override
    public void onClose() {
        if (direct) saver.leave(this, back::onClose);
        else minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
