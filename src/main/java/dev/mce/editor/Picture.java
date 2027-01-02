package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.Viewport;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

/**
 * The picture of a scene in its window with the column of panels beside it (D51). The mouse over the picture: what can
 * be pulled there first (D37), the rest leads the eye (D184).
 */
final class Picture {
    private final TimelineScreen s;
    private final Handles handles;
    final Eye eye;
    final Filming filming;
    private final ShotMarks marks;
    /** The place of the picked event. */
    private final EventSpot spot;

    /** Posing a character; while it is on, nothing else in the picture moves. */
    final Joints joints;

    /** What the picked key does, or the whole scene when none is picked. */
    final KeyPanel panel;

    private final ShotCard shots;
    private final SceneCard whole;
    private final BodyCard body;
    private final ThingCard thing;
    final SkyCard sky;
    final PlanetCard planet;
    private final SoundCard sound;
    private final TextCard text;
    private final TextHand texts;
    private final java.util.List<Card> cards;
    private final BallHand lands;
    private final Viewport port = new Viewport();
    private final Projection screen;
    private final AnswerPanel answers;
    final ScriptPanel script;
    private final DocTree tree;
    private final Handles.Host host;

    Picture(TimelineScreen s, Handles.Host host, SuggestBox box) {
        this.s = s;
        this.host = host;
        tree = host.tree();
        screen = s.session.screen;
        Suggest.Known known = s.session.known;
        answers = new AnswerPanel(host, screen, known, box);
        handles = new Handles(host, screen, s.acts::placed);
        eye = new Eye(host, s.acts::placed);
        filming = new Filming(s);
        marks = new ShotMarks(host, screen, eye, k -> {
            s.picks.only(k);
            s.picked();
            s.seek(Shots.time(k));
        });
        spot = new EventSpot(host, screen, handles::ties);
        panel = new KeyPanel(tree, known, box, host.changed(), new Retie(host, handles::ties));
        panel.twice = s.keys::twice;
        panel.remove = s.keys::delete;
        script = new ScriptPanel(tree, this::go, new Sense(host, known));
        joints = new Joints(host, screen);
        shots = new ShotCard(s, filming);
        whole = new SceneCard(s);
        body = new BodyCard(s);
        thing = new ThingCard(s);
        sky = new SkyCard(s);
        planet = new PlanetCard(s);
        sound = new SoundCard(s);
        text = new TextCard(s);
        texts = new TextHand(s);
        cards = java.util.List.of(whole.card, shots.card, body.card, thing.card, sky.card, planet.card, sound.card, text.card);
        lands = new BallHand(s, screen, planet);
    }

    /** To the moment of a key, with the key picked. */
    private void go(int track, int key) {
        joints.seek.accept(SceneKeys.number(SceneKeys.key(tree.doc, track, key), "t"));
        host.select().accept(track, key);
    }

    JsonObject here(int track, String who, boolean thing) {
        return handles.here(track, who, thing);
    }

    boolean busy() {
        return eye.busy() || handles.busy() || marks.busy() || spot.busy() || lands.busy() || texts.busy() || filming.on();
    }

    // --- the mouse ---

    /** On the panels beside the picture. */
    private boolean panels(double mx, double my) {
        for (Card c : cards) if (c.click(mx, my)) return true;
        return script.click(mx, my)
                || panel.click(mx, my)
                || answers.click(mx, my);
    }

    boolean grab(Screen on, double mx, double my, int button, boolean shown) {
        if (shown && panels(mx, my)) return true;
        if (!port.has(mx, my)) return false;
        double x = port.x(mx), y = port.y(my);
        if (filming.on() || s.running) return eye.free() && eye.grab(x, y);
        if (answers.marks.grab(on, x, y)
                || button == 0 && texts.grab(x, y)
                || spot.grab(on, x, y)
                || eye.free() && marks.grab(on, x, y)
                || handles.grab(on, x, y, button)
                || button == 0 && lands.grab(x, y)) return true;
        if (eye.grab(x, y)) return true;
        eyes();
        return true;
    }

    /** The camera cannot be led while it is somebody's eyes: says so, and offers to change that. */
    private void eyes() {
        Shots.Shot shot = Shots.at(tree.doc, host.time());
        String who = ShotWords.who(tree, shot.first());
        s.told.say(
                I18n.get("mce.editor.cut.told.eyes", who),
                I18n.get("mce.editor.cut.told.eyes.free"),
                () -> {
                    host.remember().run();
                    Shots.free(tree.doc, Shots.at(tree.doc, host.time()), eye.seen());
                    s.edited();
                });
    }

    /** True while something is held. */
    boolean drag(Screen on, double mx, double my) {
        double x = port.x(mx), y = port.y(my);
        for (Card c : cards) if (c.drag(mx)) return true;
        if (panel.drag(mx) || answers.marks.drag(on, x, y)) return true;
        if (texts.busy()) texts.drag(x, y);
        else if (lands.busy()) lands.drag(x, y);
        else if (spot.busy()) spot.drag(x, y);
        else if (handles.busy()) handles.drag(on, x, y);
        else if (marks.busy()) marks.drag(on, x, y);
        else if (eye.held()) eye.drag(on, x, y);
        else return false;
        return true;
    }

    void release() {
        cards.forEach(Card::release);
        texts.release();
        lands.release();
        panel.release();
        answers.marks.release();
        handles.release();
        marks.release();
        spot.release();
        joints.release();
        if (eye.release() && !filming.on()) s.unpick(); // a click past everything
    }

    /** Where a tile of one of the cards is, or null. */
    ScreenRectangle where(String words) {
        for (Card c : cards) {
            ScreenRectangle at = c.where(words);
            if (at != null) return at;
        }
        return null;
    }

    boolean scroll(double mx, double my, double by) {
        int way = -(int) Math.signum(by);
        if (script.scroll(mx, my, way) || panel.scroll(mx, my, way) || answers.scroll(mx, my, way)) return true;
        if (!port.has(mx, my)) return false;
        if (!s.running && texts.scroll(port.x(mx), port.y(my), by)) return true;
        if (!s.running && lands.scroll(port.x(mx), port.y(my), by)) return true;
        eye.scroll(by);
        return true;
    }

    boolean key(int code) {
        return !joints.on() && (panel.key(code) || answers.key(code) || handles.key(code) || marks.key(code));
    }

    boolean typing() {
        return panel.typing();
    }

    // --- what is shown ---

    /** What the scene shows: how bodies stand, and the answer that is worked on. */
    ScenePreviewEvent.Shot shot(ScenePreviewEvent.Shot of, Map<String, String> words) {
        var watch = joints.watch();
        ScenePreviewEvent.Shot out = of.watched(b -> {
                    watch.accept(b);
                    answers.bodies(b);
                    handles.bodies = b;
                })
                .worded(words)
                .pointed(joints.on() || of.running() ? -1 : answers.shown());
        return !joints.on() && eye.free() ? out.from(() -> eye.pose().orElse(null)) : out;
    }

    /** The picture and the marks on it stay as they are while the game shows other moments. */
    void hold(boolean on) {
        port.holds = on;
        screen.holds = on;
    }

    /** The picture alone over all the screen. */
    void whole(Screen on) {
        port.whole(on.width, on.height);
    }

    /** The picture between {@code above} and {@code bottom}, and the panels right of it. */
    void layout(Screen on, int above, int bottom, CutWords words, JsonObject key, String path) {
        spot.show(key);
        int left = on.width - KeyPanel.WIDTH - 3, top = above + 3;
        port.fit(on.width, on.height, above, left - 3, bottom);
        Shots.Shot shot = s.steps.on() ? null : s.shot();
        boolean none = key == null && s.view.picked.isEmpty();
        if (s.steps.on()) whole.card.none();
        else {
            whole.layout(left, top, none && s.picks.empty());
            top = whole.card.bottom() + 3;
        }
        shots.layout(left, top, shot);
        if (shot != null) top = shots.card.bottom() + 3;
        String who = shot == null && !s.steps.on() ? s.view.picked : "";
        boolean lies = HereKeys.thing(tree.doc, s.adds.track(who));
        boolean land = HeavenKeys.planet(tree.doc, who) >= 0;
        body.layout(left, top, lies || land ? "" : who);
        planet.layout(left, top, land ? who : "");
        thing.layout(left, top, lies ? who : "");
        if (!who.isEmpty()) top = (lies ? thing.card : land ? planet.card : body.card).bottom() + 3;
        String type = key == null || shot != null || s.steps.on() ? "" : SceneClip.text(SceneKeys.track(tree.doc, s.track), "type");
        sky.layout(left, top, type.equals("sky") ? s.track : -1);
        sound.layout(left, top, type.equals("audio") ? key : null);
        text.layout(left, top, type.equals("text") ? key : null);
        KeyCard own = land ? planet : type.equals("sky") ? sky : type.equals("audio") ? sound : type.equals("text") ? text : null;
        if (own != null) top = own.card.bottom() + 3;
        words.place(left, top);
        if (words.box.visible) top = words.below();
        // answers and the fields of the choice share the room, both can be scrolled
        int room = bottom - 4 - top;
        answers.layout(on.width, top, bottom - 4 - (panel.folded() ? 21 : room * 2 / 5), key);
        if (Answers.choice(key)) top = answers.bottom() + 3;
        JsonObject shown = shot != null && !shots.more ? null : key != null ? key : none ? tree.doc : null;
        if (own != null && !own.more) shown = null;
        if (s.picks.size() > 1 && shot == null) shown = null; // many at once are only moved
        panel.layout(on.width, top, bottom - 4, shown, key == null ? "" : path);
        script.layout(on.width, panel.bottom() + 3, bottom - 4, none);
    }

    /** Before all else: the world goes into its window. */
    void window(GuiGraphics g) {
        port.draw(g);
    }

    void panels(GuiGraphics g, Font font, double mx, double my) {
        for (Card c : cards) c.render(g, font, mx, my);
        panel.render(g, font, mx, my);
        script.render(g, font, mx, my);
        answers.render(g, font, mx, my);
    }

    /** The line about what was done, at the lower edge of the picture. */
    void told(GuiGraphics g, Font font, Told told, double mx, double my) {
        told.render(g, font, (int) port.left(), (int) port.right(), (int) port.bottom() - 4, mx, my);
    }

    void close() {
        hold(false);
        eye.stop();
        port.close();
    }

    boolean type(char c) {
        return joints.on() ? joints.type(c) : panel.type(c) || answers.type(c);
    }

    void render(GuiGraphics g, Font font, int track, double time, double mx, double my) {
        boolean over = port.has(mx, my);
        double x = over ? port.x(mx) : -99, y = over ? port.y(my) : -99;
        port.push(g);
        if (s.running) {
            if (eye.free() && !filming.on()) marks.running(s, g, time);
        } else {
            if (eye.free()) marks.render(s, g, font, s.shot() == null ? null : s.picks.last(), x, y);
            lands.render(g, x, y);
            thing.struck.render(g, screen);
            handles.render(s, g, font, track, s.height, x, y);
            answers.marks.render(s, g, x, y);
            spot.render(s, g, x, y);
            texts.render(g, x, y);
        }
        port.pop(g);
        if (filming.on()) film(g, font);
    }

    private void film(GuiGraphics g, Font font) {
        int x0 = (int) port.left(), y0 = (int) port.top(), x1 = (int) port.right(), y1 = (int) port.bottom();
        Ui.frame(g, x0, y0, x1, y1, filming.waits() ? Ui.gold() : Ui.red());
        StageScreen.told(g, font, filming.words(), x0 + 6, y0 + 6);
    }
}
