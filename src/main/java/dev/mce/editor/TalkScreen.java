package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Ui;
import dev.mce.editor.TalkFlow.Laid;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * A talk as a script (D150): one page with who says what to whom, where they are silent and what they do
 * meanwhile. Words are written right on the page; at the right are all the fields of what is picked.
 */
final class TalkScreen extends Screen {
    private static final int TOP = 40, SIDE = 246, DOLL = 104;

    private final DocumentScreen back;
    final EditorSession session;
    final DocTree tree;
    final String locale;
    final Saver saver;
    private final boolean direct;
    final DialogueGraph graph;
    private final SuggestBox box = new SuggestBox();
    final AddMenu menu = new AddMenu();
    private final TalkFigure figure = new TalkFigure();
    private FormView form;
    private TalkWords say;
    private TalkWrite write;
    private TalkCast cast;
    private TalkFlow flow;
    private TalkPaint paint;
    private TalkBar bar;
    TalkWhere where;
    TalkStage stage;
    private TalkHand hand;
    private int scroll;
    private TalkGrip grip;
    private String stranger;
    private String message = "";

    TalkScreen(DocumentScreen back, EditorSession session, DocTree tree, String locale, boolean direct) {
        super(Kinds.title(tree, session.known));
        this.back = back;
        this.session = session;
        this.tree = tree;
        this.locale = locale;
        this.direct = direct;
        this.saver = new Saver(session, tree, locale);
        this.graph = new DialogueGraph(tree);
    }

    private int right() {
        return width - SIDE - 8;
    }

    private int bottom() {
        return height - 46;
    }

    /** Where the page begins: under the picture when that is large. */
    private int top() {
        return stage.large() ? (int) stage.port.bottom() + 4 : TOP;
    }

    /** The picture has another size now. */
    void resized() {
        rebuildWidgets();
        if (hand.laid() != null) see(hand.laid());
    }

    /** The mouse is over the picture, and nothing is being written: keys lead the picture. */
    private boolean leads() {
        return stage.over() && hand.ink == null && !form.busy() && !box.visible();
    }

    @Override
    protected void init() {
        session.listen(
                l -> {
                    if (cast != null) cast.forget();
                    if (form != null) form.values.forget();
                    if (stage != null) stage.again();
                },
                d -> Opened.show(this, session, d),
                r -> message = saver.result(r));
        if (form == null) {
            form = new FormView(font, session, tree, to -> back.follow(to), p -> minecraft.setScreen(
                    PartScreen.of(this, session, tree, locale, p, form)));
            say = new TalkWords(session, tree, form.values);
            write = new TalkWrite(tree, graph, session.known, say::person);
            cast = new TalkCast(font, say::person);
            flow = new TalkFlow(font, tree, graph, say, write);
            paint = new TalkPaint(font, flow, cast, graph);
            hand = new TalkHand(this, graph, session, write, flow, box);
            grip = new TalkGrip(tree, hand, flow, write, paint, figure);
            bar = new TalkBar(this, hand, box);
            stage = new TalkStage(this, graph, hand, say, write);
            form.shows.asks = where = new TalkWhere(this, hand, box);
        }
        place();
        stage.again();
        addRenderableWidget(TalkWay.button(tree, width - 4 - TalkWay.WIDTH, 21, hand::change, this::rebuildWidgets));
        int sound = width - 8 - TalkWay.WIDTH - LetterWay.WIDTH;
        addRenderableWidget(LetterWay.button(tree, sound, 21, hand::change, this::rebuildWidgets));
        bar.put(font, right(), width, height, this::addRenderableWidget);
        layout();
        if (hand.picked == null && !flow.rows.isEmpty()) hand.pick(flow.rows.get(0).row(), -1);
        else hand.pick(hand.picked, hand.act);
    }

    private void place() {
        int room = bottom() - 2 - TOP;
        if (stage.large()) stage.place(width, height, 5, TOP + 1, right() - 1, room - 62);
        else stage.place(width, height, right() + 5, TOP + 1, width - 5, room * 11 / 20);
    }

    void layout() {
        flow.layout(right() - 10);
        stranger = write.stranger();
        cast.layout(tree, stranger, 8, 22, width - TalkWay.WIDTH - LetterWay.WIDTH - 14);
        if (hand.picked != null && hand.laid() == null) hand.pick(flow.rows.isEmpty() ? null : flow.rows.get(0).row(), -1);
        scroll = Math.clamp(scroll, 0, Math.max(0, flow.height - (bottom() - top() - 4)));
    }

    @Override
    public void tick() {
        layout();
        stage.tick();
        Laid l = playing();
        if (l != null) see(l);
    }

    /** The part that is played in the picture now, or null. */
    private Laid playing() {
        int node = stage.plays();
        for (Laid l : flow.rows) if (l.row().kind() == TalkPage.Kind.PART && l.row().node() == node) return l;
        return null;
    }

    @Override
    public void removed() {
        stage.hide();
    }

    // --- what is picked ---

    /** Something else is about to be picked. */
    void leave() {
        form.enter();
    }

    /** Shows its fields, and what can be put in there. */
    void picked(String root, boolean acts) {
        form.root = root;
        bar.picked(acts);
    }

    void save() {
        form.enter();
        message = saver.save();
    }

    void test() {
        form.enter();
        message = saver.test(hand.from());
    }

    /** The cutscene or the quest of the picked row; the way back leads here. */
    void open() {
        Suggest.Link to = hand.opens();
        if (to == null) return;
        form.enter();
        back.follow(to);
    }

    /** What the part is about is chosen right away. */
    void ask(String path) {
        form.reveal(path, true);
    }

    void see(Laid l) {
        int room = bottom() - top() - 4;
        scroll = Math.clamp(scroll, Math.max(0, l.y() + l.h() + 6 - room), Math.max(0, l.y() - 4));
    }

    // --- mouse ---

    private double px(double mx) {
        return mx - 9;
    }

    private double py(double my) {
        return my - top() - 2 + scroll;
    }

    private boolean onPage(double mx, double my) {
        return mx >= 4 && mx < right() && my >= top() && my < bottom();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu.click(mx, my) || stage.mouse.menu.click(mx, my)) return true;
        if ((form.busy() || form.over(mx, my)) && form.click(mx, my)) return true;
        if (box.inside(mx, my)) return box.click(mx, my);
        box.close();
        if (stage.over(mx, my)) {
            hand.ink = null;
            return stage.mouse.click(mx, my, button);
        }
        String who = cast.at(mx, my);
        if (who != null) {
            hand.cast(who, mx, my, hasShiftDown() || button == 1);
            return true;
        }
        if (super.mouseClicked(mx, my, button)) return true;
        if (!stage.shown() && figure.doll.figure.over(mx, my) && figure.somebody(hand.laid(), hand.act) != null) {
            grip.turn();
            return true;
        }
        setFocused(null);
        if (!onPage(mx, my)) return false;
        grip.take(px(mx), py(my), mx, my, hasShiftDown());
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return stage.mouse.drag(mx, my) || grip.drag(px(mx), py(my), dx, dy) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return stage.mouse.release(mx, my) || grip.drop() || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (menu.scroll(-(int) Math.signum(dy) * 3)) return true;
        if (box.scroll(mx, my, -(int) Math.signum(dy) * 3) || form.scroll(mx, my, dy)) return true;
        if (stage.over(mx, my)) stage.eye.scroll(dy);
        else if (!stage.shown() && figure.doll.figure.over(mx, my)) figure.doll.figure.zoom(mx, my, dy);
        else scroll -= (int) (Math.signum(dy) * 26);
        layout();
        return true;
    }

    // --- keys ---

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0, shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        if (menu.key(key) || stage.mouse.menu.key(key) || form.key(key, scan, mods)) return true;
        if (ctrl && key == GLFW.GLFW_KEY_S) {
            message = saver.save();
            return true;
        }
        if (box.key(key)) return true;
        if (tree.history.key(tree, key, mods)) {
            hand.again();
            return true;
        }
        if (!ctrl && leads() && stage.key(key)) return true;
        if (hand.ink != null && hand.inkKey(key, ctrl, shift)) return true;
        int i = hand.picked == null ? -1 : flow.rows.indexOf(flow.of(hand.picked));
        switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                i = Math.clamp(i + (key == GLFW.GLFW_KEY_UP ? -1 : 1), 0, flow.rows.size() - 1);
                if (hand.ink != null && flow.rows.get(i).key() != null) hand.write(flow.rows.get(i).row(), -1);
                else hand.pick(flow.rows.get(i).row(), -1);
                see(flow.rows.get(i));
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> hand.next();
            case GLFW.GLFW_KEY_DELETE -> hand.remove();
            case GLFW.GLFW_KEY_TAB -> hand.turn(shift);
            case GLFW.GLFW_KEY_V -> {
                if (!ctrl) return super.keyPressed(key, scan, mods);
                hand.paste(minecraft.keyboardHandler.getClipboard());
            }
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        stage.eye.lift(key);
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (menu.type(c) || box.type(c) || form.type(c, mods) || leads()) return true;
        if (c < ' ') return false;
        Laid l = hand.laid();
        if (hand.ink == null && hand.act < 0 && l != null && l.key() != null) hand.write(hand.picked, -1);
        if (hand.ink == null) return super.charTyped(c, mods);
        hand.typed(() -> hand.ink.type(String.valueOf(c)));
        return true;
    }

    // --- picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        place();
        if (stage.shown()) stage.window(g, mx, my);
        else renderBackground(g, mx, my, partial);
        bar.writing();
        g.fill(0, 0, width, TOP - 2, Ui.deep(0xE0));
        g.fill(0, bottom(), width, height, Ui.deep(0xE0));
        Deco.title(g, font, Kinds.title(tree, session.known).getString() + (tree.dirty ? " *" : ""), 10, 6);
        Laid l = hand.laid();
        String error = l == null ? null : say.nodes.error(hand.picked.node()), said = error != null ? "! " + error : stranger != null && message.isEmpty() ? I18n.get("mce.editor.talk.stranger", stranger) : message;
        String note = Ui.fit(font, said, width / 2);
        g.drawString(font, note, width - 20 - Help.room(font) - font.width(note), 6, note.startsWith("!") ? Ui.red() : Ui.soft());
        String speaks = figure.somebody(hand.laid(), hand.act);
        cast.render(g, mx, my, l != null && l.line() && hand.act < 0 ? DialogueGraph.text(l.node(), "speaker") : speaks);

        int top = top(), low = bottom() - 2;
        Ui.panel(g, 4, top, right(), low);
        g.enableScissor(5, top + 1, right() - 1, low - 1);
        g.pose().pushPose();
        g.pose().translate(9, top() + 2 - scroll, 0);
        boolean over = onPage(mx, my) && !box.inside(mx, my);
        TalkPage.Row gap = grip.gap(over, px(mx), py(my));
        Laid now = playing();
        if (now != null) g.fill(-4, now.y() + 1, -2, now.y() + now.h() - 1, Ui.gold());
        paint.page(g, new TalkPaint.State(hand.picked, hand.act, hand.ink, over ? px(mx) : -99, over ? py(my) : -99, gap, grip.word(), right() - 10));
        g.pose().popPose();
        g.disableScissor();
        scrolled(g);

        boolean doll = speaks != null && !stage.shown();
        int split = doll ? low - DOLL : low;
        form.place(right() + 4, stage.shown() && !stage.large() ? (int) stage.port.bottom() + 4 : TOP, width - 4, split);
        form.render(g, mx, my, partial);
        if (stage.shown()) stage.render(g, font, mx, my);
        figure.doll.figure.layout(right() + 4, split + 2, width - 4, doll ? low : split + 2);
        if (doll) figure.doll.render(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        String where = l == null || !l.acts() ? null : hand.where(l);
        if (where == null) g.drawString(font, Ui.fit(font, I18n.get("mce.editor.talk.hint"), right() - 14), 8, height - 38, Ui.muted());
        else g.drawString(font, Ui.fit(font, where, 90), 8, height - 38, Ui.soft());
        for (var r : renderables) r.render(g, mx, my, partial);
        form.renderBox(g, mx, my);
        box.render(g, font, mx, my, width - 10, height - 26);
        TalkFlow.Bit b = over && grip.free() && flow.at(py(my)) != null ? TalkFlow.act(flow.at(py(my)), px(mx), py(my)) : null;
        menu.render(g, font, mx, my);
        stage.tips(g, font, mx, my);
        if (b != null && !menu.visible()) tip(g, flow.at(py(my)), b.act(), mx, my);
        g.pose().popPose();
    }

    private void tip(GuiGraphics g, Laid l, int act, int mx, int my) {
        if (!l.line()) return; // it is said in words there
        JsonObject cue = DialogueGraph.list(l.node(), "acts").get(act).getAsJsonObject();
        String who = cue.has("who") ? DialogueGraph.text(cue, "who") : DialogueGraph.text(l.node(), "speaker");
        String what = say.cue(cue, "nodes[" + l.row().node() + "].acts[" + act + "]");
        g.renderTooltip(font, Component.literal(TalkWords.body(cue) ? say.person(who) + ": " + what : what), mx, my);
    }

    private void scrolled(GuiGraphics g) {
        int room = bottom() - top() - 6;
        if (flow.height <= room) return;
        int h = Math.max(12, room * room / flow.height), y = top() + 2 + (room - h) * scroll / (flow.height - room);
        g.fill(right() - 4, y, right() - 2, y + h, Ui.fade(Ui.soft(), 0.5f));
    }

    /** The same talk as boxes and arrows. */
    void graph() {
        form.enter();
        minecraft.setScreen(new GraphScreen(back, session, tree, locale, direct));
    }

    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) {
        JsonObject node = hand.picked == null ? new JsonObject() : graph.node(hand.picked.node());
        if (SoundPick.is(files)) message = SoundPick.voice(session, files, node, hand::change);
    }

    @Override
    public void onClose() {
        form.enter();
        if (direct) saver.leave(this, back::onClose);
        else minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
