package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * The whole story at once (D44): its talks, scenes, quests, places and notes, and what leads to what.
 * A click shows what is before and after, the second one opens the document.
 */
final class StoryScreen extends Screen {
    static final int TOP = 30, SIDE = 172;
    /** The words can still be read at this size. */
    private static final float CLEAR = 0.8f;

    private final Screen back;
    private final EditorSession session;
    private final Canvas canvas = new Canvas();
    private StoryGraph graph;
    private JsonObject answer;
    private String locale = "en_us";
    String picked; // stays through a reload
    /** Ticks until the map is asked for once more, and how often it was. */
    private int asks, tries;

    private String message = "";
    private boolean placed, panning;
    private UiButton story, open, play, rename, bin;
    private NameCard naming;
    /** Something is being saved, or null. */
    private ChainMaker maker;
    /** Something new is on the map and has to be shown. */
    boolean made;
    private boolean begins;

    /** The next click ties the picked one to what is under the mouse. */
    private boolean tying;

    final StoryPanel panel = new StoryPanel(this);

    StoryScreen(Screen back, EditorSession session, String locale) {
        super(Component.translatable("mce.editor.map"));
        this.back = back;
        this.session = session;
        this.locale = locale;
    }

    @Override
    protected void init() {
        session.listen(
                l -> {},
                d -> {
                    if (maker != null) maker.document(d);
                    else Opened.show(this, session, d);
                },
                this::result);
        session.onMap = m -> {
            if (made && tries++ < 20 && new StoryGraph(m, session.story).box(picked) == null) {
                asks = 5; // the new part is saved but not in the story yet
                return;
            }
            tries = 0;
            answer = m;
            build();
        };
        if (session.known.of("npc").isEmpty()) session.request("list", "", "");
        session.request("map", "", "");
        List<UiButton> row = new BarRow("mce.editor.map.")
                .add("story", Icon.STAR, this::nextStory)
                .add("open", Icon.FOLDER, this::open)
                .add("play", Icon.PLAY, this::play)
                .add("rename", Icon.PENCIL, this::rename)
                .add("erase", Icon.TRASH, this::erase)
                .add("whole", Icon.EYE, this::home)
                .add("back", Icon.BACK, this::onClose)
                .put(10, height - 24, Math.min(620, width - 20), this::addRenderableWidget);
        story = row.get(0);
        open = row.get(1);
        play = row.get(2);
        rename = row.get(3);
        bin = row.get(4);
        if (answer != null) build();
        if (naming == null) return;
        row.forEach(b -> b.active = false);
        naming.put(this::addRenderableWidget, font, width, height);
    }

    private void build() {
        List<String> stories = StoryGraph.stories(answer);
        if (maker != null) return; // it is about to change
        if (session.story == null || !stories.contains(session.story))
            session.story = stories.isEmpty() ? null : stories.get(0);
        graph = new StoryGraph(answer, session.story);
        story.visible = stories.size() > 1;
        String name = session.story == null ? "-" : session.names.words(session.story);
        int room = story.getWidth() - Icon.SIZE - 10 - font.width(Component.translatable("mce.editor.map.story", ""));
        story.setMessage(Component.translatable("mce.editor.map.story", Ui.fit(font, name, room)));
        if (!placed) home(CLEAR);
        placed = true;
        pick(picked);
        if (made && picked != null) look(picked);
        made = false;
    }

    private void nextStory() {
        List<String> stories = StoryGraph.stories(answer);
        session.story = stories.get((stories.indexOf(session.story) + 1) % stories.size());
        placed = false;
        build();
    }

    void look(String node) {
        pick(node);
        StoryGraph.Box b = graph.box(node);
        double x = b.x() + StoryGraph.WIDTH / 2.0, y = b.y() + StoryGraph.HEIGHT / 2.0;
        canvas.show(x, y, (width - SIDE) / 2.0, (TOP + bottom()) / 2.0, 1);
    }

    /** All of it in the picture, as far as it stays readable. */
    private void home() {
        home(0.3f);
    }

    /** @param least it is never smaller; a large story is seen from its beginning then */
    private void home(float least) {
        if (graph == null || graph.boxes().isEmpty()) return;
        int right = graph.boxes().stream()
                .mapToInt(b -> b.x() + StoryGraph.WIDTH)
                .max()
                .orElse(1);
        int down = graph.boxes().stream()
                .mapToInt(b -> b.y() + StoryGraph.HEIGHT)
                .max()
                .orElse(1);
        float zoom = Math.min((width - SIDE - 40f) / right, (height - TOP - 50f) / down);
        zoom = Mth.clamp(zoom, least, 1);
        double middle = Math.max(0, (width - SIDE - 40 - right * zoom) / 2);
        canvas.show(0, 0, 16 + middle, TOP + 10, zoom);
    }

    private void pick(String node) {
        picked = graph != null && graph.box(node) != null ? node : null;
        StoryGraph.Box b = picked == null ? null : graph.box(picked);
        open.active = play.active = rename.active = b != null && naming == null;
        bin.setMessage(Component.translatable(b == null ? "mce.editor.map.erase" : "mce.editor.delete"));
        bin.active = naming == null && session.story != null;
        tying = false;
    }

    /** The picked part, or all of the story when nothing is picked (D210). */
    private void erase() {
        StoryGraph.Box b = graph == null ? null : graph.box(picked);
        if (b != null) session.erase.ask(this, b.kind(), b.id());
        else if (session.story != null) session.erase.story(this, session.story);
    }

    /** Something was deleted or has come back. */
    void again() {
        session.request("list", "", "");
        session.request("map", "", "");
    }

    boolean naming() {
        return naming != null;
    }

    /** What was just made is on its way into the story. */
    private boolean waits() {
        return maker != null || made;
    }

    /** The picked part is of this kind and comes after one of the other; for lessons. */
    boolean made(String from, String kind) {
        if (naming != null || maker != null || picked == null || !picked.startsWith(kind + " ")) return false;
        return from.isEmpty()
                || graph.before(picked).stream().anyMatch(l -> l.from().startsWith(from + " "));
    }

    // --- changing the story here (D137) ---

    private void ask(String title, String name, boolean whole, NameCard.Then then) {
        String in = !whole ? null : session.story == null ? "mystory" : session.story;
        naming = new NameCard(I18n.get(title), name, in, session, then, this::asked);
        rebuildWidgets();
    }

    private void asked() {
        naming = null;
        rebuildWidgets();
    }

    private void rename() {
        StoryGraph.Box b = graph.box(picked);
        if (b == null) return;
        ask("mce.editor.map.rename", b.label(), false, (id, name) -> {
            asked();
            run(ChainMaker.rename(session, locale, b, name));
        });
    }

    /** A new part of the story, after the picked one if there is one. */
    void add(String kind) {
        if (kind.equals("trigger"))
            minecraft.setScreen(new WhenScreen(this, (when, does, name) -> add(kind, name, when, does)));
        else add(kind, I18n.get("mce.editor.home.name." + kind), "", "");
    }

    /** An event that begins the picked part. */
    void begin() {
        minecraft.setScreen(new WhenScreen(this, (when, does, name) -> {
            begins = true;
            add("trigger", name, when, does);
        }));
    }

    private void add(String kind, String called, String when, String does) {
        boolean first = begins;
        begins = false;
        StoryGraph.Box from = graph == null ? null : graph.box(picked);
        ask("mce.editor.home.new." + kind, called, true, (id, name) -> {
            asked();
            session.story = id.substring(0, id.indexOf(':'));
            DocTree made = Templates.fresh(kind, id);
            if (!when.isEmpty()) WhenScreen.put(made, when, does, session.known);
            made.call(name);
            SpotEdit.first(session, made, () -> run(first ? ChainMaker.begin(session, locale, from, made) : ChainMaker.next(session, locale, from, made)));
        });
    }

    /** The next click ties the picked one to another. */
    void tie() {
        tying = true;
    }

    private void run(ChainMaker m) {
        maker = m;
        maker.go();
    }

    private void result(JsonObject r) {
        message = EditorText.result(r);
        if (maker == null) return;
        boolean good = r.get("message").getAsString().startsWith("mce.editor.saved:");
        if (good && maker.go()) return;
        if (good) {
            picked = maker.node;
            session.story = picked.substring(picked.indexOf(' ') + 1, picked.indexOf(':'));
            made = true;
        }
        maker = null;
        session.request("list", "", "");
        session.request("map", "", "");
    }

    private void open() {
        StoryGraph.Box b = graph == null ? null : graph.box(picked);
        if (b == null) return;
        session.request("open", b.kind(), b.id());
    }

    private void play() {
        StoryGraph.Box b = graph == null ? null : graph.box(picked);
        if (b == null) return;
        session.request("play", b.kind(), b.id());
        minecraft.setScreen(null); // step back and watch it run
    }

    // --- input ---

    int bottom() {
        return height - 28;
    }

    @Override
    public void tick() {
        if (asks > 0 && --asks == 0) session.request("map", "", "");
        if (naming != null) naming.tick(this);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button) || naming != null || waits()) return true;
        if (my < TOP || my >= bottom() || graph == null) return false;
        if (mx >= width - SIDE) {
            panel.click(my);
            return true;
        }
        StoryGraph.Box b = graph.at(canvas.x(mx), canvas.y(my));
        if (tying && b != null && !b.node().equals(picked)) {
            StoryGraph.Box from = graph.box(picked);
            tying = false;
            if (Chain.after(from.kind()).contains(b.kind())) run(ChainMaker.tie(session, locale, from, b));
            else message = I18n.get("mce.editor.map.no_tie");
        } else if (b != null && b.node().equals(picked)) open();
        else if (b != null) pick(b.node());
        panning = b == null;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!panning) return super.mouseDragged(mx, my, button, dx, dy);
        canvas.drag(dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        panning = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy != 0) canvas.zoom(mx, my, dy > 0);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (naming != null && naming.key(key)) return true;
        if (key == GLFW.GLFW_KEY_F2 && picked != null) rename();
        if (key == GLFW.GLFW_KEY_DELETE && picked != null) {
            erase();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && tying) {
            tying = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER && picked != null) {
            open();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // --- drawing ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.backdrop(g, width, height);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        g.drawString(font, title, 10, 10, Ui.gold());
        if (graph == null) {
            g.drawString(font, Component.translatable("mce.editor.loading"), 14, TOP + 6, Ui.muted());
            return;
        }
        boolean over = mx < width - SIDE && my >= TOP && my < bottom();
        StoryGraph.Box hot = over ? graph.at(canvas.x(mx), canvas.y(my)) : null;
        canvas.draw(g, TOP, bottom(), () -> graph.render(g, font, picked, hot));
        g.pose().pushPose();
        g.pose().translate(0, 0, 100); // the map goes on under the panel
        if (waits()) Ui.panel(g, width - SIDE, TOP, width - 8, bottom());
        if (waits()) g.drawString(font, Component.translatable("mce.editor.map.wait"), width - SIDE + 8, TOP + 8, Ui.muted());
        else panel.draw(g, font, graph, picked, mx, my);
        g.pose().popPose();
        String hint = tying
                ? I18n.get("mce.editor.map.tie_to")
                : message.isEmpty() ? I18n.get("mce.editor.map.hint") : message;
        int left = 20 + font.width(title), room = width - left - 20 - Help.room(font);
        g.drawString(
                font,
                font.plainSubstrByWidth(hint, room),
                left,
                10,
                message.isEmpty() && !tying ? Ui.muted() : Ui.gold());
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (naming != null) naming.back(g, font);
        for (var w : renderables) w.render(g, mx, my, partial);
        g.pose().popPose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
