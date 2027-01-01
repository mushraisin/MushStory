package dev.mce.editor;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.Viewport;
import dev.mce.data.model.Cue;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.editor.TalkFlow.Laid;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * The world beside the page of a talk (D185): everybody where they are at the picked line, doing what is picked. The
 * talk plays here with a button, and what somebody shall do is shown with the mouse right in the picture.
 */
final class TalkStage {
    /** Beside the page, large over the cards of the talk (D232), or not at all. */
    enum Size {
        SIDE,
        LARGE,
        OFF
    }

    private static final int TILE = 15, STILL = 10, BEFORE = 6, AFTER = 12;
    /** Below this height of a body somebody is not there. */
    private static final double UNDER = -100;

    private record Tile(Icon icon, String words, int x, int y, Runnable does) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + TILE && my >= y && my < y + TILE;
        }
    }

    final TalkScreen on;
    final EditorSession session;
    final TalkHand hand;
    final TalkWords say;
    final StageWorld world;
    final StageHand mouse;
    final Viewport port = new Viewport();
    final Eye eye;
    private final DocTree tree;
    private final DialogueGraph graph;

    private TalkFilm.Film film;
    private SceneDef scene;
    /** How they are posed now, by what they are called in the picture. */
    private Map<String, Touches.Body> bodies = Map.of();

    private int hash, act = -2;
    private TalkPage.Row row;
    private double clock;
    private int till;
    private boolean running, whole;
    /** Frames until it is looked whether the one it is about can be seen. */
    private int looks;

    private List<Tile> tiles = List.of();
    private double mouseX, mouseY;

    TalkStage(TalkScreen on, DialogueGraph graph, TalkHand hand, TalkWords say, TalkWrite write) {
        this.on = on;
        this.session = on.session;
        this.tree = on.tree;
        this.graph = graph;
        this.hand = hand;
        this.say = say;
        world = new StageWorld(session.known, tree, write::words);
        eye = new Eye(
                new Handles.Host(tree, () -> null, world::frame, () -> 0, () -> {}, (a, b) -> {}, () -> {}), p -> {});
        mouse = new StageHand(this);
    }

    // --- how large it is ---

    boolean shown() {
        return session.stage != Size.OFF;
    }

    boolean large() {
        return session.stage == Size.LARGE;
    }

    private void size(Size to) {
        session.stage = to;
        if (to == Size.OFF) hide();
        else hash = 0;
        on.resized();
    }

    /** Between the cards below the world and the page of the script. */
    void turn() {
        size(large() ? Size.SIDE : Size.LARGE);
    }

    /** As high as the picture is at this width, but not higher than {@code most}. */
    void place(int width, int height, int left, int top, int right, int most) {
        int h = large() ? most : Math.min(most, (right - left) * height / width);
        port.fit(width, height, left, top, right, top + h);
        int x = (int) port.right() - 2 - (large() ? 2 : 4) * TILE, y = (int) port.top() + 2;
        List<Tile> out = new ArrayList<>();
        out.add(new Tile(running ? Icon.PAUSE : Icon.PLAY, running ? "stop" : "play", x, y, this::play));
        out.add(new Tile(Icon.FIT, "fit", x + TILE, y, () -> fit(true)));
        if (!large()) {
            out.add(new Tile(Icon.GROW, "large", x + 2 * TILE, y, this::turn));
            out.add(new Tile(Icon.CROSS, "off", x + 3 * TILE, y, () -> size(Size.OFF)));
        }
        tiles = out;
    }

    // --- what is shown ---

    /** Nothing of it is in the world any more. */
    void hide() {
        running = false;
        hash = 0;
        eye.stop();
        port.close();
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty()));
    }

    /** They may stand somewhere else by now, or it is known only now where. */
    void again() {
        if (Minecraft.getInstance().player == null) return;
        var was = world.frame();
        world.forget();
        hash = 0;
        if (!was.equals(world.frame())) eyes = false;
    }

    /** The author looks at the talk as it stands now. */
    private boolean eyes;

    void tick() {
        if (!shown()) return;
        Laid l = hand.laid();
        TalkPage.Row now = l == null ? null : l.row();
        int is = tree.doc.hashCode() * 31 + tree.text.hashCode() + 1;
        boolean other = now == null ? row != null : !TalkFlow.same(now, row);
        if (other) mouse.chosen = null;
        if (other || act != hand.act || is != hash) {
            boolean words = !other && act == hand.act && hand.ink != null;
            row = now;
            act = hand.act;
            hash = is;
            if (world.changed()) eyes = false;
            make(l);
            whole = false;
            moment(!words);
            if (!eyes) fit(false);
            eyes = true;
            looks = 3;
        } else if (running && ++clock >= till) {
            running = false;
            clock = till;
            post();
        }
    }

    private void make(Laid l) {
        int node = l == null ? -1 : l.row().node(), item = l != null && l.other() ? l.row().item() : -1;
        film = TalkFilm.of(tree.doc, graph, node, item, l == null ? null : l.row().way(), world);
        SceneDef.CODEC.parse(JsonOps.INSTANCE, film.scene()).result().ifPresent(s -> scene = s);
    }

    /** The same once more, for example from another place. */
    void redo() {
        hash = 0;
    }

    private TalkFilm.Mark mark() {
        if (film == null || row == null) return null;
        return film.mark(row.node(), row.kind() == TalkPage.Kind.OTHER ? row.item() : -1, act);
    }

    /** The picked line at its beginning; something that is done is done once more. */
    private void moment(boolean does) {
        TalkFilm.Mark m = mark();
        int from = m == null ? 0 : m.from(), end = m == null ? 0 : m.till();
        running = does && m != null && act >= 0 && end > from;
        till = Math.min(film.length(), end + AFTER);
        clock = running ? Math.max(0, from - BEFORE) : act >= 0 ? till : from + Math.min(STILL, (end - from) / 2);
        post();
    }

    /** The talk from the picked place on, or stops it. */
    void play() {
        if (film == null) return;
        running = !running || !whole;
        whole = running;
        TalkFilm.Mark m = mark();
        if (running) clock = m == null || m.from() + 2 >= film.length() ? 0 : m.from();
        till = film.length();
        post();
    }

    private void post() {
        if (scene == null) return;
        var shot = session.known.shot(scene, world.frame(), Minecraft.getInstance().level, (int) clock, running);
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.of(
                shot.watched(b -> bodies = b).worded(film.texts()).from(() -> eye.pose().orElse(null)))));
    }

    /** The part that is said or done now while the talk plays, or -1. */
    int plays() {
        TalkFilm.Mark m = running && whole ? film.at((int) clock) : null;
        return m == null ? -1 : m.node();
    }

    // --- who is where ---

    /** Whom it is about: who was clicked, else who does or says what is picked. */
    String who() {
        if (mouse.chosen != null) return mouse.chosen;
        Laid l = hand.laid();
        if (l == null) return first();
        List<com.google.gson.JsonElement> acts = DialogueGraph.list(l.node(), "acts");
        JsonObject cue = act >= 0 && act < acts.size() ? acts.get(act).getAsJsonObject() : null;
        if (cue == null && l.mime() && !acts.isEmpty()) cue = acts.get(0).getAsJsonObject();
        String who = cue != null && cue.has("who")
                ? DialogueGraph.text(cue, "who")
                : l.said() ? DialogueGraph.text(graph.node(l.row().node()), "speaker") : "";
        return who.isEmpty() ? first() : who;
    }

    private String first() {
        return Cast.of(tree.doc).stream().findFirst().orElse(Cue.PLAYER);
    }

    record Stands(String npc, Vec3 feet) {}

    /** Everybody in the picture, in the world. */
    List<Stands> all() {
        List<Stands> out = new ArrayList<>();
        AnchorFrame f = world.frame();
        bodies.forEach((id, b) -> {
            if (b.feet().y() < UNDER) return;
            V3 w = f.toWorld(b.feet());
            out.add(new Stands(film.npc(id), new Vec3(w.x(), w.y(), w.z())));
        });
        return out;
    }

    /** Where a place of the world is in the window; null behind the author. */
    float[] spot(Vec3 at) {
        Projection.Spot s = session.screen.of(on.width, on.height, at);
        return s.behind()
                ? null
                : new float[] {port.outX(on.width / 2.0 + s.x()), port.outY(on.height / 2.0 + s.y())};
    }

    // --- the eye ---

    /** From aside, so that all of them are seen; {@code near}: only the one it is about and who is by them. */
    private void fit(boolean near) {
        int t = (int) clock;
        List<V3> all = new ArrayList<>();
        var line = scene == null ? null : new dev.mce.runtime.timeline.SceneTimeline(scene, Map.of());
        String about = who();
        V3 one = null;
        if (line != null)
            for (String id : film.names().keySet().stream().toList()) {
                V3 p = line.actor(id, t).map(x -> x.pos()).orElse(null);
                if (p == null || p.y() < UNDER) continue;
                all.add(p);
                if (film.npc(id).equals(about)) one = p;
            }
        all.add(V3.ZERO);
        V3 m = one == null ? all.get(0) : one;
        eye.at(StageView.of(world.frame(), all, m, near ? 5 : 9));
        eye.stop();
    }

    /** Whoever it is about has gone out of the picture: the eye comes after them. */
    private void follow() {
        if (looks == 0 && !(running && (int) clock % 20 == 0) || eye.busy()) return;
        if (looks > 0 && --looks > 0) return;
        TalkFilm.Mark m = running && whole ? film.at((int) clock) : null;
        String about = m == null ? who() : DialogueGraph.text(graph.node(m.node()), "speaker");
        for (Stands s : all()) {
            if (!s.npc().equals(about)) continue;
            Projection.Spot at = session.screen.of(on.width, on.height, s.feet().add(0, 1.2, 0));
            boolean out = at.behind() || Math.abs(at.x()) > on.width * 0.46 || Math.abs(at.y()) > on.height * 0.46;
            if (out) fit(true);
        }
    }

    // --- mouse and keys ---

    boolean over(double mx, double my) {
        return shown() && port.has(mx, my);
    }

    /** The mouse is on it now. */
    boolean over() {
        return over(mouseX, mouseY);
    }

    boolean tile(double mx, double my) {
        for (Tile t : tiles)
            if (t.has(mx, my)) {
                t.does.run();
                return true;
            }
        return false;
    }

    /** Keys belong to the picture while the mouse is over it. */
    boolean key(int code) {
        if (code == GLFW.GLFW_KEY_SPACE) play();
        else if (code == GLFW.GLFW_KEY_F) fit(true);
        else return eye.press(code);
        return true;
    }

    // --- the picture ---

    /** Before all else: the world goes into its window. */
    void window(GuiGraphics g, double mx, double my) {
        mouseX = mx;
        mouseY = my;
        eye.frame();
        follow();
        port.draw(g);
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        int x0 = (int) port.left(), y0 = (int) port.top(), x1 = (int) port.right(), y1 = (int) port.bottom();
        g.enableScissor(x0, y0, x1, y1);
        if (film != null) mouse.render(g, font, mx, my);
        g.fillGradient(x0, y1 - 22, x1, y1, 0x00000000, 0xC0000000);
        g.drawString(font, Ui.fit(font, told(over(mx, my)), x1 - x0 - 10), x0 + 5, y1 - 11, 0xFFE4E8F2, false);
        g.disableScissor();
        Ui.frame(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, running && whole ? Ui.gold() : Ui.line());
        g.fill(tiles.get(0).x - 1, tiles.get(0).y - 1, x1 - 1, tiles.get(0).y + TILE + 1, 0xA0101420);
        for (Tile t : tiles) {
            boolean hot = t.has(mx, my);
            if (hot) g.fill(t.x, t.y, t.x + TILE, t.y + TILE, Ui.picked());
            t.icon.draw(g, t.x + 3, t.y + 3, hot ? Ui.gold() : 0xFFE4E8F2);
        }
    }

    /** What is said now, or what a click does. */
    private String told(boolean over) {
        TalkFilm.Mark m = running && whole ? film.at((int) clock) : null;
        if (m != null) {
            JsonObject n = graph.node(m.node());
            String words = film.texts().getOrDefault(DialogueGraph.text(n, "text"), "");
            return words.isEmpty()
                    ? I18n.get("mce.editor.stage.plays")
                    : say.person(DialogueGraph.text(n, "speaker")) + ": " + words;
        }
        return world.elsewhere() && !over
                ? I18n.get("mce.editor.stage.elsewhere")
                : I18n.get(mouse.hint(), say.person(who()));
    }

    void tips(GuiGraphics g, Font font, int mx, int my) {
        mouse.menu.render(g, font, mx, my);
        if (!shown() || mouse.menu.visible()) return;
        for (Tile t : tiles)
            if (t.has(mx, my)) g.renderTooltip(font, Component.translatable("mce.editor.stage." + t.words), mx, my);
    }
}
