package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.selftest.Told;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.editor.TalkFlow.Laid;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * A talk as a script (D150): one page with who says what to whom, where they are silent and what they do
 * meanwhile. Words are written right on the page; at the right are all the fields of what is picked.
 */
final class TalkScreen extends Screen implements Side.On, TopBar.On, Told {
    private static final int TOP = 38, DOLL = 104, TELL = 13;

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
    private TalkSide side;
    private TalkLane lane;
    private TopBar line;
    TalkWhere where;
    TalkStage stage;
    private TalkHand hand;
    private int scroll, nth; // which of the rows is picked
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
        return width - (width >= 860 ? 236 : width >= 620 ? 204 : 186) - 8;
    }

    /** Where the page ends, or the picture with the cards below it. */
    private int bottom() {
        return height - TELL - (cards() ? TalkLane.HEIGHT : 0);
    }

    private int top() {
        return TOP;
    }

    /** The talk as cards below the world; else as a page to write on. */
    boolean cards() {
        return stage.large();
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
            side = new TalkSide(this, hand, box);
            lane = new TalkLane(font, flow, cast, write, hand);
            stage = new TalkStage(this, graph, hand, say, write);
            form.shows.asks = where = new TalkWhere(this, hand, box);
        }
        place();
        stage.again();
        addRenderableWidget(TalkWay.button(tree, right() - TalkWay.WIDTH, 20, hand::change, this::rebuildWidgets));
        int sound = right() - 4 - TalkWay.WIDTH - LetterWay.WIDTH;
        addRenderableWidget(LetterWay.button(tree, sound, 20, hand::change, this::rebuildWidgets));
        line = new TopBar(this, left(), this::addRenderableWidget).back(this::onClose);
        line.usual(this::save, this::test, () -> WhatNext.show(this, session, saver, tree, locale), tree, hand::again);
        line.small("mce.editor.talk.graph", Icon.BRANCH, this::graph);
        line.small(cards() ? "mce.editor.talk.script" : "mce.editor.talk.cards", cards() ? Icon.TEXT : Icon.WORLD, stage::turn);
        line.small("mce.editor.side.list", Icon.CHOICE, session.side::toggle);
        layout();
        if (hand.picked == null && !flow.rows.isEmpty()) hand.begin(!session.known.has(tree.kind, tree.id));
        else hand.pick(hand.picked, hand.act);
    }

    private int left() {
        return 0;
    }

    @Override
    public boolean whole() {
        return true;
    }

    @Override
    public void go(Runnable then) {
        form.enter();
        hand.tidy();
        saver.leave(this, () -> {
            session.request("close", "", tree.ns);
            then.run();
        });
    }

    @Override
    public String here() {
        return "dialogue " + tree.id;
    }

    private void place() {
        int room = bottom() - 2 - TOP;
        if (cards()) stage.place(width, height, 4, TOP + 1, right() - 1, room);
        else stage.place(width, height, right() + 5, TopBar.TALL + 3, width - 5, height > 420 ? room / 3 : room / 4);
    }

    void layout() {
        flow.layout(right() - left() - 10);
        stranger = write.stranger();
        cast.layout(tree, stranger, left() + 6, 21, right() - TalkWay.WIDTH - LetterWay.WIDTH - 10);
        lane.layout(0, bottom(), width);
        if (hand.picked != null && hand.laid() == null) // taken away or taken back: what stands there now
            hand.pick(flow.rows.isEmpty() ? null : flow.rows.get(Math.min(nth, flow.rows.size() - 1)).row(), -1);
        nth = hand.picked == null ? 0 : Math.max(0, flow.rows.indexOf(hand.laid()));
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
        line.test.setMessage(Component.translatable(hand.from().isEmpty() ? "mce.editor.test" : "mce.editor.test_here"));
    }

    @Override
    public Optional<ScreenRectangle> told(String words) {
        return side.told(words).or(() -> form.told(words));
    }

    void save() {
        form.enter();
        hand.tidy();
        message = saver.save();
    }

    void test() {
        form.enter();
        hand.tidy();
        message = saver.test(hand.from());
    }

    /** The cutscene or the quest of the picked row; the way back leads here. */
    void open() {
        Suggest.Link to = hand.opens();
        if (to == null) return;
        form.enter();
        back.follow(to);
    }

    /** Where in the document the words of a row are. */
    String words(Laid l) {
        String field = l.line() || l.other() || l.row().kind() == TalkPage.Kind.WAY ? "text" : l.node().has("prompt") ? "prompt" : null;
        return field == null ? null : form.root + "." + field;
    }

    /** What the part is about is chosen right away. */
    void ask(String path) {
        form.reveal(path, true);
    }

    void see(Laid l) {
        lane.layout(0, bottom(), width);
        lane.see(l);
        int room = bottom() - top() - 4;
        scroll = Math.clamp(scroll, Math.max(0, l.y() + l.h() + 6 - room), Math.max(0, l.y() - 4));
    }

    // --- mouse ---

    private double px(double mx) {
        return mx - 9 - left();
    }

    private double py(double my) {
        return my - top() - 2 + scroll;
    }

    private boolean onPage(double mx, double my) {
        return !cards() && mx >= left() + 4 && mx < right() && my >= top() && my < bottom();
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
        if (side.click(mx, my) || cards() && lane.click(mx, my)) return true;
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
        return stage.mouse.drag(mx, my) || lane.drag(mx) || grip.drag(px(mx), py(my), dx, dy) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return stage.mouse.release(mx, my) || lane.release(tree) || grip.drop() || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (menu.scroll(-(int) Math.signum(dy) * 3)) return true;
        if (box.scroll(mx, my, -(int) Math.signum(dy) * 3) || form.scroll(mx, my, dy)) return true;
        if (cards() && lane.scroll(mx, my, dy)) return true;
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
            save();
            return true;
        }
        if (box.key(key)) return true;
        if (tree.history.key(tree, key, mods)) {
            hand.again();
            if (hand.laid() != null) see(hand.laid());
            return true;
        }
        if (!ctrl && leads() && stage.key(key)) return true;
        if (hand.ink != null && TalkKeys.write(hand, key, ctrl, shift)) return true;
        int i = hand.picked == null ? -1 : flow.rows.indexOf(flow.of(hand.picked));
        switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                i = Math.clamp(i + (key == GLFW.GLFW_KEY_UP ? -1 : 1), 0, flow.rows.size() - 1);
                if (hand.ink != null && flow.rows.get(i).key() != null) hand.write(flow.rows.get(i).row(), -1);
                else hand.pick(flow.rows.get(i).row(), -1);
                see(flow.rows.get(i));
            }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> lane.step(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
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
        if (hand.ink == null) return form.type(c, mods) || super.charTyped(c, mods);
        hand.typed(() -> hand.ink.type(String.valueOf(c)));
        return true;
    }

    // --- picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        place();
        if (stage.shown()) stage.window(g, mx, my);
        else renderBackground(g, mx, my, partial);
        g.fill(0, TopBar.TALL, right(), TOP - 1, Ui.deep(0xF0));
        g.fill(0, bottom(), width, height, Ui.deep(0xF0));
        line.render(g, Icon.TALK, Kinds.title(tree, session.known).getString(), tree.dirty);
        Laid l = hand.laid();
        String speaks = figure.somebody(l, hand.act);
        cast.render(g, mx, my, l != null && l.line() && hand.act < 0 ? DialogueGraph.text(l.node(), "speaker") : speaks);
        for (var r : renderables) r.render(g, mx, my, partial);
        if (cards()) lane.render(g, menu.visible() ? -99 : mx, my, playing());
        else page(g, mx, my);

        boolean doll = speaks != null && !stage.shown();
        int low = height - TELL - (cards() ? TalkLane.HEIGHT : 0) - 3, split = doll ? low - DOLL : low;
        int from = stage.shown() && !cards() ? (int) stage.port.bottom() + 4 : TopBar.TALL + 2;
        form.place(right() + 4, side.place(right() + 4, from, width - 4 - right(), split), width, split);
        side.render(g, font, mx, my);
        form.render(g, mx, my, partial);
        if (stage.shown()) stage.render(g, font, mx, my);
        figure.doll.figure.layout(right() + 4, split + 2, width, doll ? low : split + 2);
        if (doll) figure.doll.render(g);
        g.fill(0, height - TELL, width, height, 0xFF0B0D14);
        String told = told(l, mx, my);
        g.drawString(font, Ui.fit(font, told, width - 12), 6, height - TELL + 3, told.startsWith("!") ? Ui.red() : message.isEmpty() ? Ui.muted() : Ui.gold(), false);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        form.renderBox(g, mx, my);
        box.render(g, font, mx, my, width - 10, height - 26);
        TalkFlow.Bit b = onPage(mx, my) && grip.free() && flow.at(py(my)) != null ? TalkFlow.act(flow.at(py(my)), px(mx), py(my)) : null;
        menu.render(g, font, mx, my);
        stage.tips(g, font, mx, my);
        if (b != null && !menu.visible()) tip(g, flow.at(py(my)), b.act(), mx, my);
        g.pose().popPose();
    }

    /** The line at the bottom: what is wrong, what is under the mouse, or what can be done. */
    private String told(Laid l, int mx, int my) {
        String error = l == null ? null : say.nodes.error(hand.picked.node()), lane = cards() ? this.lane.told(mx, my) : null;
        if (lane != null) return lane;
        if (error != null) return "! " + error;
        if (!message.isEmpty()) return message;
        if (stranger != null) return I18n.get("mce.editor.talk.stranger", stranger);
        return I18n.get(cards() ? "mce.editor.studio.talk.hint" : "mce.editor.talk.hint");
    }

    /** The talk as a page to write on. */
    private void page(GuiGraphics g, int mx, int my) {
        int top = top(), low = bottom() - 2;
        Ui.panel(g, left() + 4, top, right(), low);
        g.enableScissor(left() + 5, top + 1, right() - 1, low - 1);
        g.pose().pushPose();
        g.pose().translate(left() + 9, top() + 2 - scroll, 0);
        boolean over = onPage(mx, my) && !box.inside(mx, my);
        TalkPage.Row gap = grip.gap(over, px(mx), py(my));
        Laid now = playing();
        if (now != null) g.fill(-4, now.y() + 1, -2, now.y() + now.h() - 1, Ui.gold());
        paint.page(g, new TalkPaint.State(hand.picked, hand.act, hand.ink, over ? px(mx) : -99, over ? py(my) : -99, gap, grip.word(), right() - left() - 10));
        g.pose().popPose();
        g.disableScissor();
        scrolled(g);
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
