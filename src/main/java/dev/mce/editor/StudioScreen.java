package dev.mce.editor;

import com.google.gson.JsonElement;
import dev.mce.client.selftest.Told;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.lwjgl.glfw.GLFW;

/**
 * The editor of quests, events and characters, laid out like that of cutscenes (D232): the world in the middle, below it all
 * the document is made of as cards, at the right what can be added and the settings of the chosen card.
 */
final class StudioScreen extends StageScreen implements TopBar.On, Told, StudioStage.Host {
    private static final int LINE = 13, SOON = 10; // ticks between looks at who stands where

    final FormView form;
    final AddMenu menu = new AddMenu();
    final Plan plan;
    private final String locale;
    private final Card tiles = new Card(), head = new Card();
    private final StudioStage stage;
    private final NpcLook look;
    private final FaceSwitches moves;
    private Lane lane;
    private TopBar bar;
    /** The whole form in the column, when no card is chosen. */
    private boolean all;

    private String begun;
    private int age;
    private double mouseX, mouseY;

    StudioScreen(DocumentScreen doc, EditorSession session, DocTree tree, String locale, String begun) {
        super(doc, session, tree, locale);
        this.locale = locale;
        this.begun = begun;
        form = new FormView(net.minecraft.client.Minecraft.getInstance().font, session, tree, doc::follow, this::part);
        form.spots.saves = this::save;
        plan = Plan.of(this);
        stage = new StudioStage(this);
        look = new NpcLook(session, tree);
        moves = new FaceSwitches(tree);
        form.shows.file = () -> look.ask(told -> message = told);
        if (look.shown()) form.shows.dresser = (model, then) -> look.dress(model, then, told -> message = told);
    }

    @Override
    protected void init() {
        session.listen(
                l -> form.values.forget(),
                d -> Opened.show(this, session, d),
                r -> message = r.has("skin") || r.has("model") ? look.arrived(r) : saver.result(r));
        if (lane == null) lane = new Lane(font, new TalkCast(font, id -> session.known.called("npc", id)), tree);
        form.values.forget();
        bar = new TopBar(this, 0, this::addRenderableWidget).back(this::onClose);
        bar.usual(
                this::save,
                this::test,
                Chain.after(tree.kind).isEmpty() ? null : this::next,
                tree,
                this::changed);
        bar.small("mce.editor.studio.all", Icon.FIELD, () -> {
            form.enter();
            minecraft.setScreen(doc);
        });
        bar.small("mce.editor.side.list", Icon.CHOICE, session.side::toggle);
        place();
        if (lane.picked == null && !all) lane.picked = lane.first();
        turned();
        if (begun != null) {
            Block of = owner(begun);
            if (of != null) pick(of);
            form.reveal(begun, true);
            begun = null;
        }
        plan.begins();
    }

    /** The card that has a field of the document. */
    private Block owner(String field) {
        for (Block.Group g : plan.groups())
            for (Block b : g.blocks()) if (!b.empty() && List.of(b.only().split(" ")).contains(field)) return b;
        return null;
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

    private void place() {
        stage.place(3, TopBar.TALL + 2, right() - 3, low() - 3);
        plan.place(3, TopBar.TALL + 2, right() - 3, low() - 3);
        lane.layout(plan.groups(), 0, low(), width);
        int x = right(), y = TopBar.TALL + 2;
        tiles.wide = head.wide = column();
        tiles.begin(x, y, Plan.say("add"), Icon.PLUS);
        plan.tiles(tiles);
        tiles.end();
        y = tiles.bottom() + 3;
        Block b = lane.block(lane.picked);
        head.begin(x, y, b == null ? Plan.say("all") : b.head(), b == null ? Icon.FIELD : b.icon());
        if (b != null) {
            boolean one = b.index() >= 0;
            head.keep(one ? this::copy : null, one || single(b) ? this::remove : null, () -> {});
            if (one && Trial.can(tree, Form.row(tree, b.path()))) head.button(Icon.PLAY, Plan.say("try"), this::look);
            if (one && Asks.has(Form.row(tree, b.path()).value())) head.button(Icon.PENCIL, Asks.say("open"), () -> asks(b.path()));
        }
        head.end();
        form.root = b == null ? "" : b.path();
        form.only = b == null || !b.path().isEmpty() ? null : Set.of(b.only().split(" "));
        form.place(x, head.bottom() + 2, x + column(), low() - 3);
    }

    /** One field that may be missing can be taken away as a whole. */
    private boolean single(Block b) {
        if (b.only().equals(PersonPlan.PLACE)) return true;
        return !b.only().isEmpty() && !b.only().contains(" ") && Pieces.optional("doc:" + tree.kind, b.only());
    }

    /** The figure is seen while it is dressed, as it is now and not as it was saved. */
    private boolean dressed() {
        Block b = lane.picked;
        return look.shown() && b != null && b.path().isEmpty() && !b.only().equals(PersonPlan.PLACE);
    }

    // --- what is chosen ---

    @Override
    public Optional<ScreenRectangle> told(String words) {
        return Card.told(words, tiles, head).or(() -> form.told(words));
    }

    String only() {
        return lane == null || lane.picked == null ? "" : lane.picked.only();
    }

    @Override
    public boolean placing() {
        return lane.picked != null && !plan.hint(lane.picked).isEmpty();
    }

    @Override
    public EditorSession session() {
        return session;
    }

    @Override
    public DocTree tree() {
        return tree;
    }

    @Override
    public StudioScreen screen() {
        return this;
    }

    @Override
    public boolean eyes() {
        return plan.eyes();
    }

    @Override
    public boolean blocks() {
        return plan.blocks();
    }

    void pick(Block b) {
        form.enter();
        form.box.close();
        message = "";
        all = false;
        lane.picked = b;
        place();
        lane.reveal();
        turned();
    }

    /** All that can be set, in one long list. */
    void fields() {
        form.enter();
        all = true;
        lane.picked = null;
        place();
        turned();
    }

    Block picked() {
        return lane == null ? null : lane.picked;
    }

    /** One of some words, asked under the hand. */
    void ask(List<Suggest.Option> all, java.util.function.Consumer<String> then) {
        form.enter();
        form.box.near(mouseX, mouseY);
        form.box.open(all, o -> then.accept(o.value()));
    }

    /** Something new is there: it is chosen and its first words are written at once. */
    void added(String path) {
        lane.layout(plan.groups(), 0, low(), width);
        Block b = lane.find(path);
        if (b != null) pick(b);
        form.reveal(path, true);
    }

    /** The same when nothing of it has to be written. */
    void chosen(String path) {
        lane.layout(plan.groups(), 0, low(), width);
        Block b = lane.find(path);
        if (b != null) pick(b);
    }

    /** One more of a list, whose kind is chosen now; then the words of it are written. */
    void list(String list, String words) {
        form.enter();
        form.more(list, mouseX, mouseY, path -> {
            chosen(path);
            form.reveal(path + "." + words, true);
        });
    }

    /** A mechanic is made step by step in a window of its own (D269). */
    void asks(String path) {
        if (!Asks.has(Form.row(tree, path).value())) return;
        form.enter();
        form.box.close();
        form.reveal(path, false); // the questions are there, not here
        part(path);
    }

    /** Asks for the value of a field, also of one that is not set yet. */
    void offer(String field) {
        open(owner(field) == null ? field : owner(field).only(), field);
    }

    /** The settings of some fields, with one of them being changed at once. */
    void open(String only, String field) {
        pick(Block.own(Icon.FIELD, 0, "", "", only));
        form.root = "";
        form.only = Set.of(only.split(" "));
        form.press(field, mouseX, mouseY);
    }

    /** One more of a list; which one is asked when there are several kinds. */
    void list(String list) {
        form.enter();
        form.more(list, mouseX, mouseY, this::added);
    }

    private void turned() {
        stage.show(plan.focus(lane.picked), true);
    }

    private void changed() {
        form.values.forget();
        place();
        stage.show(plan.focus(lane.picked), false);
    }

    private void copy() {
        form.enter();
        Block b = lane.block(lane.picked);
        String made = b == null ? null : tree.duplicate(Form.row(tree, b.path()));
        if (made != null) added(made);
    }

    private void remove() {
        form.enter();
        Block b = lane.block(lane.picked);
        if (b == null) return;
        if (b.only().equals(PersonPlan.PLACE)) form.spots.stand("away", null);
        else if (b.index() >= 0) {
            int i = b.index();
            String list = b.list();
            form.take(b.path(), true);
            lane.layout(plan.groups(), 0, low(), width);
            Block next = lane.find(list + "[" + i + "]");
            lane.picked = next != null ? next : lane.find(list + "[" + (i - 1) + "]");
        } else if (single(b)) {
            form.take(b.only(), true);
            lane.picked = null;
        } else return;
        place();
        if (lane.picked == null) lane.picked = lane.first();
        place();
        turned();
    }

    /** The action is looked at in the game. */
    private void look() {
        form.enter();
        JsonElement action = Form.row(tree, lane.picked.path()).value();
        session.trial.begin(tree, action);
    }

    void body() {
        form.enter();
        PersonScreen.ask(session, tree, false, () -> {});
    }

    void face() {
        form.enter();
        if (look.person()) minecraft.setScreen(new FaceScreen(this, session, tree, locale));
        else message = "! " + Plan.say("npc.no_face");
    }

    private void part(String path) {
        minecraft.setScreen(PartScreen.of(this, session, tree, locale, path, form));
    }

    // --- the document ---

    @Override
    void save() {
        form.enter();
        super.save();
    }

    @Override
    void test() {
        form.enter();
        super.test();
    }

    @Override
    void next() {
        form.enter();
        super.next();
    }

    @Override
    public void go(Runnable then) {
        form.enter();
        super.go(then);
    }

    @Override
    public void onClose() {
        form.enter();
        super.onClose();
    }

    @Override
    public void removed() {
        stage.hide();
    }

    @Override
    public void tick() {
        if (++age % SOON == 0) stage.show(plan.focus(lane.picked), false);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        form.enter();
        if (SoundPick.is(files)) message = SoundPick.bring(session, files, id -> {});
        else if (tree.kind.equals("npc")) message = look.take(files);
    }

    // --- the mouse ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        mouseX = mx;
        mouseY = my;
        if (menu.click(mx, my)) return true;
        if (form.click(mx, my)) return true;
        if (tiles.click(mx, my) || head.click(mx, my)) return true;
        if (super.mouseClicked(mx, my, button)) return true;
        if (dressed() && look.person() && moves.click(mx, my)) return true;
        if (dressed() && look.press(mx, my)) return true;
        if (plan.press(mx, my)) return true;
        Block b = lane.press(mx, my);
        if (b != null) {
            if (b.empty()) b.does().run();
            else pick(b);
            return true;
        }
        return stage.click(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (look.drag(dx, dy) || plan.drag(mx, my) || stage.drag(mx, my)) return true;
        if (lane.drag(mx, my)) {
            place();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        look.release();
        if (lane.release() | plan.release()) changed();
        StudioStage.Aim at = stage.release(mx, my);
        if (at != null && placing()) {
            plan.aimed(lane.picked, at);
            changed();
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (menu.scroll(-(int) Math.signum(dy) * 3) || form.scroll(mx, my, dy) || lane.scroll(mx, my, dy)) return true;
        if (dressed() && look.zoom(mx, my, dy)) return true;
        if (stage.over(mx, my)) stage.scroll(dy);
        return true;
    }

    // --- the keys ---

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (menu.key(key)) return true;
        if (ctrl && key == GLFW.GLFW_KEY_F) {
            fields();
            form.find();
            return true;
        }
        if (form.key(key, scan, mods)) return true;
        if (ctrl && key == GLFW.GLFW_KEY_S) {
            save();
            return true;
        }
        if (tree.history.key(tree, key, mods)) {
            changed();
            return true;
        }
        if (!ctrl && plan.key(key)) return true;
        if (!ctrl && stage.over() && stage.key(key)) return true;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                lane.step(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
                if (lane.picked != null) pick(lane.picked);
            }
            case GLFW.GLFW_KEY_DELETE -> remove();
            case GLFW.GLFW_KEY_D -> {
                if (!ctrl) return false;
                copy();
            }
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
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

    // --- the picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        mouseX = mx;
        mouseY = my;
        place();
        stage.window(g, mx, my);
        bar.render(g, Kinds.icon(tree.kind), Kinds.title(tree, session.known).getString(), tree.dirty);
        for (var r : renderables) r.render(g, mx, my, partial);
        stage.render(g, font, placing() ? plan.hint(lane.picked) : "");
        plan.render(g, menu.visible() ? -1 : mx, my);
        if (dressed()) figure(g, mx, my);
        else if (stage.far()) StageScreen.told(g, font, stage.away(), (int) stage.port.left() + 5, low() - 23);
        lane.render(g, menu.visible() ? -1 : mx, my);
        g.fill(0, height - LINE, width, height, 0xFF0B0D14);
        String bad = form.trouble(mx, my);
        if (bad == null) bad = lane.trouble(mx, my);
        String told = bad != null ? "! " + bad : message.isEmpty() ? plan.hint() : message;
        int ink = told.startsWith("!") ? Ui.red() : message.isEmpty() ? Ui.muted() : Ui.gold();
        g.drawString(font, Ui.fit(font, told, width - 12), 6, height - LINE + 3, ink, false);
        tiles.render(g, font, mx, my);
        head.render(g, font, mx, my);
        form.render(g, mx, my, partial);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        form.renderBox(g, mx, my);
        g.pose().popPose();
        menu.render(g, font, mx, my);
    }

    /** The character as they are dressed now, over the left side of the picture. */
    private void figure(GuiGraphics g, int mx, int my) {
        int x0 = 6, x1 = x0 + NpcLook.WIDTH, y0 = TopBar.TALL + 5, y1 = low() - 6, foot = look.person() ? y1 - FaceSwitches.HEIGHT : y1;
        g.fillGradient(x0, y0, x1, y1, 0xE0202739, 0xE0121622);
        Ui.frame(g, x0, y0, x1, y1, Ui.line());
        look.layout(x0, y0, x1, foot);
        look.render(g, font, x0, foot, form.hot);
        if (!look.person()) return;
        moves.layout(x0, foot, x1 - x0);
        moves.render(g, font, mx, my);
    }
}
