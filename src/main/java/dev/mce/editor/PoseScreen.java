package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * The animation editor (D23, D45): the figure in the middle is posed by its bones, the tree of bones is on
 * the left, exact numbers on the right and the keys of every bone below. A change makes a key at the
 * time mark. The document stays the one of {@link DocumentScreen}.
 */
final class PoseScreen extends StageScreen implements RigBoard.Host {
    private static final int TOP = 24, LEFT = BoneTree.WIDTH + 12, RIGHT = Numbers.WIDTH + 12;

    /** What the mouse holds when it is not a handle, a number or a key. */
    private enum Hand {
        NONE,
        VIEW,
        PAN
    }

    private final FigureView figure = new FigureView();
    private final Ties ties;
    private final RigBoard board;
    private final Rig rig;
    private final AnimEvents events;
    private final EffectView view;
    private final SuggestBox eases = new SuggestBox();
    private final RestBlock rest;
    private AnimDef anim;
    private final Wearer wearer;
    private int time;
    private double playing, mouseX, mouseY;
    private boolean running;
    private Hand hand = Hand.NONE;
    private Part shown;
    private UiButton play, loop, into, hold;
    private RigTools tools;

    PoseScreen(DocumentScreen doc, EditorSession session, DocTree tree, String locale) {
        super(doc, session, tree, locale);
        ties = new AnimTies(tree.doc, this, () -> time);
        board = new RigBoard(this, () -> time);
        rig = board.rig;
        wearer = new Wearer(session, figure);
        events = new AnimEvents(tree, this, board.sheet, session.known, eases, this::changed);
        view = new EffectView(figure);
        rest = new RestBlock(tree.doc, figure, eases, this::begin, this::changed);
    }

    @Override
    protected void init() {
        session.listen(l -> {}, d -> {}, r -> message = saver.result(r));
        wearer.dress();
        List<UiButton> made = new BarRow("mce.editor.pose.")
                .add("play", Icon.PLAY, this::togglePlay)
                .add("loop", Icon.LOOP, () -> flag("loop"))
                .add("into", Icon.START, this::from)
                .add("hold", Icon.HOLD, () -> flag("hold"))
                .add("mirror", Icon.MIRROR, () -> here(PoseKeys::mirror))
                .add("ease", Icon.EASE, () -> eases.open(RigTools.eases(), o -> board.sheet.ease(o.value(), time)))
                .add("remove", Icon.TRASH, () -> board.sheet.remove(time))
                .add("who", Icon.NPC, () -> wearer.choose(eases))
                .add("save", Icon.SAVE, this::save)
                .add("next", Icon.NEXT, () -> UsedIn.offer(this, session, saver, tree, eases))
                .add("back", Icon.BACK, this::onClose)
                .put(8, height - 22, width - 14, this::addRenderableWidget);
        play = made.get(0).primary();
        loop = made.get(1);
        into = made.get(2);
        hold = made.get(3);
        tools = new RigTools(rig, LEFT + 3, TOP + 3, width - LEFT - RIGHT - 6, this::addRenderableWidget);
        rest.button(LEFT + 3, RigBoard.sheetTop(height) - 7, this::addRenderableWidget);
        list(8, 5);
        changed();
    }

    // --- the document ---

    /** Changes the key at the time mark, if there is one. */
    private void here(Consumer<JsonObject> edit) {
        int i = PoseKeys.at(tree.doc, time);
        if (i < 0) return;
        begin();
        edit.accept(PoseKeys.key(tree.doc, i));
        changed();
    }

    private void changed() {
        message = "";
        var parsed = AnimDef.CODEC.parse(JsonOps.INSTANCE, tree.doc);
        parsed.result().ifPresent(a -> anim = a);
        parsed.error().ifPresent(e -> message = "! " + e.message());
        loop.picked(is("loop"));
        hold.picked(is("hold"));
        into.visible = is("loop");
        into.picked(into() > 0);
        rest.show(anim);
        time = Math.min(time, length());
        path();
    }

    private boolean is(String flag) {
        return tree.doc.has(flag) && tree.doc.get(flag).getAsBoolean();
    }

    private void flag(String name) {
        begin();
        if (is(name)) tree.doc.remove(name);
        else tree.doc.addProperty(name, true);
        changed();
    }

    @Override
    public int into() {
        return PoseKeys.into(tree.doc);
    }

    private void from() {
        begin();
        PoseKeys.into(tree.doc, time, length());
        changed();
    }

    private BodyPose pose(double t) {
        BodyPose out = new BodyPose();
        out.places(figure.places);
        if (anim != null) out.add(anim, t, 1);
        return out;
    }

    /** The way the picked part goes through the whole animation. */
    private void path() {
        shown = rig.part;
        List<AnimDef.Key> all = anim == null ? List.of() : anim.keys();
        rig.path = all.size() < 2
                ? List.of()
                : rig.way(this::pose, all.get(0).t(), all.get(all.size() - 1).t());
    }

    // --- for the handles, the numbers and the scale ---

    @Override
    public BodyPose pose() {
        return pose(time);
    }

    @Override
    public Vector3f look() {
        return new Vector3f();
    }

    @Override
    public void begin() {
        if (running) togglePlay();
        history.remember(tree);
    }

    @Override
    public void cancel() {
        history.undo(tree);
        changed();
    }

    @Override
    public void set(String field, String id, V3 to) {
        PoseKeys.set(PoseKeys.need(tree.doc, time), field, id, to);
        PoseKeys.anchor(keys(), time, field, id);
        changed();
    }

    @Override
    public JsonArray keys() {
        return PoseKeys.keys(tree.doc);
    }

    @Override
    public void keys(JsonArray next) {
        tree.doc.add("keys", next);
        PoseKeys.length(tree.doc, length());
        changed();
    }

    @Override
    public int length() {
        return PoseKeys.length(tree.doc);
    }

    @Override
    public void length(int ticks) {
        PoseKeys.length(tree.doc, ticks);
        changed();
    }

    @Override
    public void seek(int t) {
        if (running) togglePlay();
        time = Math.max(0, Math.min(length(), t));
    }

    @Override
    public void pick(Part p) {
        rig.part = p;
    }

    @Override
    public DocTree tree() {
        return tree;
    }

    @Override
    public Ties ties() {
        return ties;
    }

    @Override
    public void undone() {
        changed();
    }

    // --- playing ---

    private void togglePlay() {
        running = !running;
        playing = time >= length() ? 0 : time;
        play.icon(running ? Icon.PAUSE : Icon.PLAY);
        play.setMessage(Component.translatable(running ? "mce.editor.pose.pause" : "mce.editor.pose.play"));
    }

    @Override
    public void tick() {
        if (!running) return;
        int length = length();
        AnimEvents.sound(anim, (int) playing);
        playing++;
        if (playing > length && is("loop")) playing -= length - into();
        time = (int) Math.min(playing, length);
        if (playing > length) togglePlay();
    }

    // --- drawing ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.backdrop(g, width, height);
        boolean all = veil.open();
        int x0 = all ? LEFT : 0,
                y0 = all ? TOP : 0,
                x1 = all ? width - RIGHT : width,
                y1 = all ? RigBoard.sheetTop(height) - 4 : height;
        figure.layout(x0, y0, x1, y1);
        wearer.frame();
        double now = running ? Math.min(length(), playing + partial) : time;
        view.render(g, AnimEvents.dots(anim, now, this::pose), true, pose(now), () -> {});
        if (running || !veil.handles()) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400); // over the figure, which has a depth
        g.enableScissor(x0 + 1, y0 + 1, x1 - 1, y1 - 1);
        boolean free = !eases.inside(mx, my) && !(all && tools.over(mx, my)) && !rest.over(mx, my) && hand == Hand.NONE;
        rig.render(g, font, figure, mx, my, free && figure.over(mx, my));
        rest.handles(g, font, mx, my);
        g.disableScissor();
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (rig.part != shown) {
            figure.face(rig.part.onFace());
            path();
        }
        renderBackground(g, mx, my, partial);
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        veil.apply(this);
        board.layout(width, height, TOP, veil.open(), AnimEvents.HEIGHT);
        events.layout(width, height - 26 - AnimEvents.HEIGHT, TOP + 24, width - RIGHT + 2, veil.open());
        if (veil.open()) panels(g, mx, my, partial);
        veil.render(g, font, width, 10, false, mx, my);
        g.pose().popPose();
    }

    private void panels(GuiGraphics g, int mx, int my, float partial) {
        tools.show();
        for (var w : renderables) w.render(g, mx, my, partial);
        dev.mce.client.ui.Deco.title(g, font, title.getString() + (tree.dirty ? " *" : ""), 32, 9);
        int room = width - 72 - font.width(title) - Help.room(font) - Veil.room(font);
        Ui.note(g, font, message, 48 + font.width(title), 9, room);
        int now = PoseKeys.at(tree.doc, time);
        board.render(
                g,
                font,
                now < 0 ? null : PoseKeys.key(tree.doc, now),
                running ? Math.min(length(), playing + partial) : time,
                mx,
                my);
        events.render(g, font, mx, my);
        eases.render(g, font, mx, my, width / 2 + 60, height - 26);
    }

    // --- the mouse ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (eases.click(mx, my) || veil.click(mx, my)) return true;
        if (rig.busy()) return rig.click(figure, mx, my, button);
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        if (running && (board.over(mx, my) || events.over(mx, my))) togglePlay();
        if (events.click(mx, my, time) || board.click(mx, my, button) || rest.click(mx, my, button)) return true;
        if (figure.over(mx, my)) {
            if (running) togglePlay();
            if (button != 2 && veil.handles()) rig.click(figure, mx, my, button);
            if (!rig.busy()) hand = button == 1 || Mods.shift() ? Hand.PAN : Hand.VIEW;
        }
        return true;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        mouseX = mx;
        mouseY = my;
        rig.move(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (rig.move(mx, my)) return true;
        if (events.drag(mx) || board.drag(mx, my) || rest.drag(dx, dy)) return true;
        switch (hand) {
            case VIEW -> figure.turn(dx, dy);
            case PAN -> figure.pan(dx, dy);
            default -> {
                return super.mouseDragged(mx, my, button, dx, dy);
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        hand = Hand.NONE;
        board.release();
        events.release();
        rest.release();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (events.scroll(mx, my, (int) Math.signum(dy)) || board.scroll(mx, my, (int) Math.signum(dy))) return true;
        if (figure.over(mx, my)) figure.zoom(mx, my, dy);
        return true;
    }

    // --- the keyboard ---

    @Override
    public boolean charTyped(char c, int mods) {
        return eases.visible() && eases.type(c) || events.type(c) || board.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (eases.visible() && eases.key(code)) return true;
        if (board.typing(code) || events.key(code)) return true;
        if (!running && rig.key(figure, code, mods, mouseX, mouseY)) return true;
        if (veil.key(code, mods) || veil.back(code)) return true;
        if (board.key(code, mods, session)) return true;
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        int step = (mods & GLFW.GLFW_MOD_SHIFT) != 0 ? 5 : 1;
        switch (code) {
            case GLFW.GLFW_KEY_SPACE -> togglePlay();
            case GLFW.GLFW_KEY_LEFT -> seek(time - step);
            case GLFW.GLFW_KEY_RIGHT -> seek(time + step);
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_KP_1 -> figure.side(180, 0);
            case GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_KP_3 -> figure.side(270, 0);
            case GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_KP_7 -> figure.side(180, 90);
            case GLFW.GLFW_KEY_HOME -> figure.home();
            case GLFW.GLFW_KEY_S -> {
                if (ctrl) save();
            }
            default -> {
                return super.keyPressed(code, scan, mods);
            }
        }
        return true;
    }
}
