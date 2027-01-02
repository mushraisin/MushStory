package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.selftest.Told;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.editor.Ask.Mark;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * A mechanic is made step by step (D269): what is asked stands below as cards, the answer is given at the right or right in
 * the world, and at the end it is tried.
 */
final class AskScreen extends Screen implements TopBar.On, Told, StudioStage.Host {
    private static final int LINE = 13;
    private static final double NEAR = 8;

    private final Screen back;
    private final EditorSession session;
    private final DocTree tree;
    private final String locale;
    final String path;
    final FormView form;
    final AddMenu menu = new AddMenu();
    private final Saver saver;
    private final Asks asks;
    private final StudioStage stage;
    private final Card card = new Card();
    private final Icon icon;
    private Lane lane;
    private TopBar bar;
    private Ask now;
    private String message = "";

    private Mark held;
    private int heldAt;
    private boolean pulled, turns;
    private double mouseX, mouseY;

    AskScreen(Screen back, EditorSession session, DocTree tree, String locale, String path, FormView from) {
        super(Component.literal(Plan.big(FormWords.piece(Pieces.context(tree, path, Form.row(tree, path).value().getAsJsonObject()), 0))));
        this.back = back;
        this.session = session;
        this.tree = tree;
        this.locale = locale;
        this.path = path;
        form = from.beside();
        form.root = path;
        saver = new Saver(session, tree, locale);
        JsonObject o = Form.row(tree, path).value().getAsJsonObject();
        icon = Icon.of(Suggest.text(o, "type"), NodeWords.icon(o));
        asks = Asks.of(this, Suggest.text(o, "type"));
        now = asks.all.stream().filter(a -> a.lacks.get()).findFirst().orElse(asks.all.get(0));
        stage = new StudioStage(this);
    }

    @Override
    protected void init() {
        session.listen(l -> form.values.forget(), d -> Opened.show(this, session, d), r -> message = saver.result(r));
        if (lane == null) lane = new Lane(font, new TalkCast(font, id -> session.known.called("npc", id)), tree);
        form.values.forget();
        bar = new TopBar(this, 0, this::addRenderableWidget).back(this::onClose);
        bar.usual(this::save, "mce.editor.ask.try", this::tries, null, tree, this::changed);
        bar.small("mce.editor.studio.all", Icon.FIELD, () -> {
            form.enter();
            minecraft.setScreen(PartScreen.plain(this, session, tree, locale, path, form));
        });
        place();
        changed();
        see(true);
    }

    // --- where all of it is ---

    private int column() {
        return width >= 860 ? 236 : width >= 620 ? 204 : 186;
    }

    private int right() {
        return width - column() - 4;
    }

    private int low() {
        return height - LINE - Lane.HEIGHT;
    }

    private Block block(Ask a) {
        int n = asks.all.indexOf(a) + 1;
        boolean lacks = a.lacks.get();
        Block b = Block.own(lacks ? Icon.WARNING : a.icon, lacks ? Plan.RED : a.color, n + ". " + Asks.say(a.key), a.says.get(), a.key);
        return a.who.get().isEmpty() ? b.shows(a.thing.get()) : b.of(a.who.get());
    }

    private void place() {
        stage.place(3, TopBar.TALL + 2, right() - 3, low() - 3);
        List<Block> cards = new ArrayList<>();
        for (Ask a : asks.all) cards.add(block(a));
        lane.card = Math.clamp((width - 12) / cards.size() - 5, 84, 122);
        lane.layout(List.of(new Block.Group(Asks.say("steps"), "", cards)), 0, low(), width);
        lane.picked = cards.get(asks.all.indexOf(now));
        int x = right(), y = TopBar.TALL + 2;
        card.wide = column();
        card.begin(x, y, Asks.say(now.key + ".q"), now.icon);
        card.keep(null, null, () -> tree.history.remember(tree));
        now.card.accept(card);
        int next = asks.all.indexOf(now) + 1;
        onward(next);
        card.end();
        form.only = now.fields;
        form.root = now.root == null ? path : now.root.get();
        form.place(x, card.bottom() + 2, x + column(), low() - 3);
    }

    private void onward(int next) {
        if (next < asks.all.size()) card.button(Icon.NEXT, Asks.say("next", Asks.say(asks.all.get(next).key)), () -> pick(asks.all.get(next)));
        else card.button(Icon.PLAY, Asks.say("try"), this::tries);
    }

    // --- what the questions ask of the window ---

    /** This question is open. */
    boolean asks(String key) {
        return now != null && now.key.equals(key);
    }

    /** Something in the document is different. */
    void changed() {
        if (Form.row(tree, path) == null) {
            minecraft.setScreen(back); // undone together with the whole action
            return;
        }
        form.values.forget();
        asks.shows();
        place();
        see(false);
    }

    void see(boolean turn) {
        if (!asks.own()) stage.show(now.focus.get(), turn);
    }

    void added(String where) {
        changed();
        form.reveal(where, true);
    }

    void tell(String what) {
        message = what;
    }

    void pick(DocTree.Row r) {
        form.enter();
        form.pick(r, mouseX, mouseY);
    }

    /** A character is moved to where the author clicked. */
    void stand(String npc, Vec3 at) {
        if (npc.isEmpty()) return;
        session.request("stand", "move " + n(at.x) + " " + n(at.y) + " " + n(at.z), npc);
    }

    private static double n(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private void pick(Ask a) {
        form.enter();
        form.box.close();
        message = "";
        now = a;
        form.scroll = 0;
        changed();
        lane.reveal();
        see(true);
    }

    private void tries() {
        form.enter();
        session.trial.begin(tree, Form.row(tree, path).value());
    }

    private void save() {
        form.enter();
        message = saver.save();
    }

    // --- the picture is of this window ---

    @Override
    public EditorSession session() {
        return session;
    }

    @Override
    public DocTree tree() {
        return tree;
    }

    @Override
    public Screen screen() {
        return this;
    }

    @Override
    public boolean alone() {
        return true;
    }

    @Override
    public boolean placing() {
        return now.puts != null && held == null && mark(mouseX, mouseY) < 0;
    }

    @Override
    public void draw(SpotLines lines) {
        now.lines.accept(lines);
        for (Mark m : now.marks.get()) lines.box(StudioStage.body(m.at()).contract(0, 1.5, 0), 0xFF000000 | m.color());
    }

    private float[] seen(Mark m) {
        Projection.Spot s = session.screen.of(width, height, m.at().add(0, 0.5, 0));
        return s.behind() ? null : new float[] {stage.port.outX(width / 2.0 + s.x()), stage.port.outY(height / 2.0 + s.y())};
    }

    /** The mark under the mouse, or -1. */
    private int mark(double mx, double my) {
        List<Mark> all = now.marks.get();
        int best = -1;
        double near = NEAR;
        for (int i = 0; i < all.size(); i++) {
            float[] at = seen(all.get(i));
            double far = at == null ? 99 : Math.hypot(at[0] - mx, at[1] - my);
            if (far < near) {
                near = far;
                best = i;
            }
        }
        return stage.over(mx, my) ? best : -1;
    }

    private void marks(GuiGraphics g, double mx, double my) {
        List<Mark> all = now.marks.get();
        int hot = held != null ? heldAt : mark(mx, my);
        g.enableScissor((int) stage.port.left(), (int) stage.port.top(), (int) stage.port.right(), (int) stage.port.bottom());
        for (int i = 0; i < all.size(); i++) {
            float[] at = seen(all.get(i));
            if (at == null) continue;
            String s = all.get(i).words();
            int w = Math.max(11, font.width(s) + 6), x = Math.round(at[0]) - w / 2, y = Math.round(at[1]) - 6;
            g.fill(x, y, x + w, y + 12, i == hot ? 0xF0384060 : 0xD0141824);
            Ui.frame(g, x, y, x + w, y + 12, i == hot ? Ui.gold() : 0xFF000000 | all.get(i).color());
            g.drawString(font, s, x + (w - font.width(s) + 1) / 2, y + 2, i == hot ? 0xFFFFFFFF : Ui.text(), false);
        }
        g.disableScissor();
    }

    private void words(GuiGraphics g, double mx, double my) {
        if (asks.hand() == null) return;
        var port = stage.port;
        float k = (port.right() - port.left()) / width;
        g.enableScissor((int) port.left(), (int) port.top(), (int) port.right(), (int) port.bottom());
        g.pose().pushPose();
        g.pose().translate(port.left(), port.top(), 0);
        g.pose().scale(k, k, 1);
        asks.hand().render(g, port.x(mx), port.y(my), asks.beside());
        g.pose().popPose();
        g.disableScissor();
    }

    // --- the mouse ---

    @Override
    public Optional<ScreenRectangle> told(String words) {
        return Card.told(words, card).or(() -> form.told(words));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        mouseX = mx;
        mouseY = my;
        if (menu.click(mx, my)) return true;
        if (form.box.visible() || form.busy() || !now.fields.isEmpty()) if (form.click(mx, my)) return true;
        if (card.click(mx, my)) return true;
        if (super.mouseClicked(mx, my, button)) return true;
        Block b = lane.press(mx, my);
        if (b != null) {
            for (Ask a : asks.all) if (a.key.equals(b.only())) pick(a);
            return true;
        }
        if (asks.hand() != null && button == 0 && stage.over(mx, my) && asks.hand().grab(stage.port.x(mx), stage.port.y(my))) return true;
        int at = mark(mx, my);
        if (at >= 0) {
            Mark m = now.marks.get().get(at);
            if (button == 1 && m.away() != null) m.away().run();
            else if (button == 0) {
                held = m;
                heldAt = at;
                pulled = false;
            }
            return true;
        }
        turns = asks.own() && stage.over(mx, my);
        return turns || stage.click(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        mouseX = mx;
        mouseY = my;
        if (card.drag(mx) || asks.hand() != null && asks.hand().drag(stage.port.x(mx), stage.port.y(my))) return true;
        if (held != null) {
            StudioStage.Aim a = held.moves() == null ? null : stage.aim(mx, my);
            if (a == null) return true;
            if (!pulled) tree.history.remember(tree);
            pulled = true;
            held.moves().accept(a.at());
            changed();
            return true;
        }
        if (turns) {
            asks.turn(dx / (stage.port.right() - stage.port.left()) * width, dy / (stage.port.right() - stage.port.left()) * width);
            return true;
        }
        return stage.drag(mx, my) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        card.release();
        turns = false;
        if (asks.hand() != null && asks.hand().release()) return true;
        if (held != null) {
            Mark m = held;
            held = null;
            if (!pulled && m.click() != null) m.click().run();
            return true;
        }
        StudioStage.Aim at = stage.release(mx, my);
        if (at != null && now.puts != null) now.puts.accept(at);
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (menu.scroll(-(int) Math.signum(dy) * 3) || card.scroll(mx, my, dy) || form.scroll(mx, my, dy) || lane.scroll(mx, my, dy)) return true;
        if (stage.over(mx, my) && (asks.hand() == null || !asks.hand().scroll(stage.port.x(mx), stage.port.y(my), dy))) stage.scroll(dy);
        return true;
    }

    // --- the keys ---

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (menu.key(key) || form.key(key, scan, mods)) return true;
        if (ctrl && key == GLFW.GLFW_KEY_S) {
            save();
            return true;
        }
        if (tree.history.key(tree, key, mods)) {
            changed();
            return true;
        }
        if (!ctrl && stage.over() && stage.key(key)) return true;
        int at = asks.all.indexOf(now), to = key == GLFW.GLFW_KEY_LEFT ? at - 1 : key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_ENTER ? at + 1 : -1;
        if (to >= 0 && to < asks.all.size()) {
            pick(asks.all.get(to));
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        stage.lift(key);
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return menu.type(c) || form.type(c, mods) || super.charTyped(c, mods);
    }

    @Override
    public void tick() {
        if (minecraft.player.tickCount % 10 == 0) changed();
    }

    @Override
    public void removed() {
        stage.hide();
        asks.gone();
    }

    @Override
    public void onClose() {
        form.enter();
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- the picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        mouseX = mx;
        mouseY = my;
        if (Form.row(tree, path) == null) return;
        place();
        stage.window(g, mx, my);
        bar.render(g, icon, title.getString(), tree.dirty);
        for (var r : renderables) r.render(g, mx, my, partial);
        stage.render(g, font, now.puts != null && !asks.own() && !stage.far() ? Asks.say(now.key + ".put") : "");
        marks(g, mx, my);
        words(g, mx, my);
        if (!asks.own() && stage.far()) StageScreen.told(g, font, stage.away(), (int) stage.port.left() + 5, low() - 23);
        lane.render(g, menu.visible() ? -1 : mx, my);
        g.fill(0, height - LINE, width, height, 0xFF0B0D14);
        String bad = now.fields.isEmpty() ? null : form.trouble(mx, my);
        String told = bad != null ? "! " + bad : message.isEmpty() ? Asks.say(asks.own() ? asks.help() : asks.hand() != null ? "help.words" : now.marks.get().isEmpty() ? "help" : "help.marks") : message;
        int ink = told.startsWith("!") ? Ui.red() : message.isEmpty() ? Ui.muted() : Ui.gold();
        g.drawString(font, Ui.fit(font, told, width - 12), 6, height - LINE + 3, ink, false);
        card.render(g, font, mx, my);
        if (!now.fields.isEmpty()) form.render(g, mx, my, partial);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        form.renderBox(g, mx, my);
        g.pose().popPose();
        menu.render(g, font, mx, my);
    }
}
