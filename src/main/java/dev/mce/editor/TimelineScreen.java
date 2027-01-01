package dev.mce.editor;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.SceneDef;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The editor of a scene (D21, D184): the picture of the scene, under it the scale of time with shots, characters and
 * all they do, and beside it what is picked. The document is the one open in the {@link DocumentScreen} behind it.
 */
final class TimelineScreen extends StageScreen implements dev.mce.client.selftest.Told {
    static final int NONE = -1;

    final SuggestBox box = new SuggestBox();
    final AddMenu menu = new AddMenu();
    /** The menu of the right button. */
    final CutMenu right = new CutMenu();

    final Picks picks = new Picks();
    final Told told = new Told();
    final CutView view;
    private final CutLook look;
    final CutKeys keys = new CutKeys(this);
    final CutAdds adds = new CutAdds(this);
    final CutDrag drag;
    private final CutInput input = new CutInput(this);
    final CutActs acts = new CutActs(this);
    private final CutBar bar = new CutBar(this);
    private final TimelineBar poses = new TimelineBar(this);
    private final CutFilm film;
    final ScenePlace place;
    final StepPanel steps;
    final SceneOffers offers;
    final Picture picture;
    int track = NONE, key = NONE;
    int time;
    boolean running;
    private double clock;
    SceneDef scene;
    private SceneTimeline line;
    CutWords words;

    @Override
    public java.util.Optional<net.minecraft.client.gui.navigation.ScreenRectangle> told(String words) {
        return java.util.Optional.ofNullable(picture.where(words));
    }

    TimelineScreen(DocumentScreen doc, EditorSession session, DocTree tree, String locale) {
        super(doc, session, tree, locale);
        view = new CutView(tree, ShotWalls.film(this));
        look = new CutLook(view);
        drag = new CutDrag(this);
        offers = new SceneOffers(
                box, menu, tree, session, () -> time, this::made, this::ask, this::tell);
        place = new ScenePlace(session, tree, history);
        steps = new StepPanel(tree, session, place, box, new StepHost(this, session, place, offers));
        picture = new Picture(
                this,
                new Handles.Host(
                        tree,
                        () -> line,
                        place::frame,
                        () -> time,
                        () -> history.remember(tree),
                        this::select,
                        this::changed),
                box);
        picture.joints.seek = this::seek;
        picture.script.shows(steps);
        KeyAdds.wire(picture.panel, this::editKey, menu, place, this::tell, this);
        film = new CutFilm(this, place);
    }

    SceneTimeline line() {
        return line;
    }

    Eye eye() {
        return picture.eye;
    }

    @Override
    protected void init() {
        session.listen(
                l -> {
                    if (!place.arrived()) show();
                },
                d -> {},
                r -> message = saver.result(r));
        session.request("list", "", "");
        if (posing()) poses.init();
        else bar.init(width);
        if (!posing()) place.offer(this);
        addRenderableWidget((words = new CutWords(tree)).box);
        addWidget(steps.words);
        picked();
        changed();
    }

    void button(UiButton b) {
        addRenderableWidget(b);
    }

    /** The buttons are other ones now. */
    void again() {
        rebuildWidgets();
    }

    /** A list lies over the window. */
    @Override
    public boolean busy() {
        return menu.visible() || box.visible() || right.visible();
    }

    /** Nothing moves and nothing is asked, so pictures of shots can be taken. */
    boolean rests() {
        return veil.open() && !running && !posing() && !busy() && !steps.on() && !drag.busy() && !picture.busy();
    }

    boolean posing() {
        return picture.joints.on();
    }

    // --- preview ---

    /** The document changed: decode it again and show the current moment. */
    void changed() {
        if (told.text().startsWith("!")) told.none();
        var parsed = SceneDef.CODEC.parse(JsonOps.INSTANCE, steps.trial() == null ? tree.doc : steps.trial());
        parsed.result().ifPresent(s -> {
            scene = s;
            line = new SceneTimeline(s, java.util.Map.of());
        });
        parsed.error().ifPresent(e -> message = "! " + e.message());
        film.changed();
        show();
    }

    /** The keys of the scene are other ones: also the step that is tried begins from it. */
    void edited() {
        picks.refresh(tree.doc);
        picked();
        if (steps.on()) steps.refresh();
        else changed();
        time = Math.min(time, SceneKeys.duration(tree.doc));
    }

    /** What happens next, in plain words (D120). */
    void step() {
        if (running) togglePlay();
        eye().free(false);
        steps.open(time);
    }

    void show() {
        if (scene == null || film.takes()) return;
        int t = box.trying() > 0 && selected() != null ? SceneKeys.seen(selected(), box.trying()) : time;
        var shot = session.known.shot(picture.joints.shown(scene), place.frame(), minecraft.level, t, running);
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.of(picture.shot(shot.named(tree.id), steps.texts()))));
    }

    /** Through the camera of the scene, or freely. */
    void look(boolean free) {
        eye().free(free);
        show();
    }

    void togglePlay() {
        eye().stop();
        running = !running;
        if (running && time >= SceneKeys.duration(tree.doc)) time = 0;
        clock = time;
        show();
    }

    void seek(int t) {
        if (running) togglePlay();
        time = Math.clamp(t, 0, SceneKeys.duration(tree.doc));
        show();
    }

    @Override
    public void tick() {
        if (box.trying() > 0) show();
        if (steps.on()) {
            if (steps.asks()) setFocused(steps.words);
            boolean was = running;
            running = steps.trial() != null && !busy();
            boolean again = running && (!was || clock < steps.from() || clock > steps.till());
            if (again) time = (int) (clock = steps.from());
            if (again || !running) show();
        }
        if (running) {
            clock += line == null ? 1 : line.extras().speed(clock); // slow motion is slow here too
            time = (int) clock;
            if (!steps.on() && time >= SceneKeys.duration(tree.doc)) togglePlay();
        }
        picture.filming.tick();
    }

    @Override
    public void removed() {
        film.stop();
        picture.close();
        running = false;
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty()));
    }

    @Override
    protected void onClose(boolean back) {
        view.pictures.close();
    }

    @Override
    public void onClose() {
        onClose(true);
        super.onClose();
    }

    // --- what is picked ---

    void select(int t, int k) {
        picks.only(SceneKeys.find(tree.doc, t, k) == null ? List.of() : List.of(SceneKeys.key(tree.doc, t, k)));
        track = t;
        key = k;
        view.picked = SceneClip.whose(tree.doc, t, selected());
        words.show(selected());
        view.reveal(selected());
    }

    /** After another key was picked. */
    void picked() {
        if (!adds.there(view.picked)) view.picked = ""; // undone, or taken away
        int[] at = picks.place(tree.doc);
        if (at[0] >= 0) select(at, picks.all());
        else {
            track = adds.track(view.picked);
            key = NONE;
            words.show(null);
        }
    }

    private void select(int[] at, java.util.Collection<JsonObject> all) {
        JsonObject had = selected();
        track = at[0];
        key = at[1];
        view.picked = all.size() > 1 && Shots.track(tree.doc) != track ? "" : SceneClip.whose(tree.doc, track, selected());
        if (had == selected() && words.wanted) return;
        words.show(selected());
        view.reveal(selected());
    }

    /** A character or a thing is picked, and none of its keys. */
    void row(String who) {
        picks.clear();
        view.picked = who;
        picked();
    }

    void unpick() {
        row("");
    }

    JsonObject selected() {
        return SceneKeys.find(tree.doc, track, key);
    }

    /** The shot that is picked, or null. */
    Shots.Shot shot() {
        JsonObject last = picks.last();
        return last == null || track != Shots.track(tree.doc) ? null : Shots.with(tree.doc, last);
    }

    void made(int[] at) {
        select(at[0], at[1]);
        edited();
        if (words.wanted) setFocused(words.box); // what it says is written right away
    }

    /** Runs what needs a place in the world. */
    void need(Runnable then) {
        String no = place.need(then);
        if (!no.isEmpty()) message = no;
    }

    /** The words of the picked key are written now. */
    void typing() {
        if (words.wanted) setFocused(words.box);
        else if (selected() != null && shot() == null) editKey();
    }

    void offer(int toTrack, String path) {
        offers.pieces(toTrack, path, acts::thing);
    }

    private void ask(String field) {
        picture.panel.ask(field);
    }

    /** Sounds from the computer are pulled into the window. */
    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) {
        if (SoundPick.is(files)) message = SoundPick.bring(session, files, offers::sound);
    }

    void editKey() {
        if (selected() != null) doc.reveal(SceneKeys.path(track, key));
        minecraft.setScreen(doc);
    }

    // --- input: what it means says CutInput ---

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        return input.key(code, scan, mods) || super.keyPressed(code, scan, mods);
    }

    @Override
    public boolean keyReleased(int code, int scan, int mods) {
        eye().lift(code);
        return super.keyReleased(code, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return input.lists(mx, my) || super.mouseClicked(mx, my, button) || input.click(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return input.drag(mx, my) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        picture.joints.moved(mx, my);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return menu.type(c) || box.type(c) || picture.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        input.release();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return input.scroll(mx, my, dy);
    }

    // --- drawing ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!message.isEmpty()) told.say(message);
        message = "";
        eye().frame();
        view.loud = picks.size() == 1 && SoundWaves.sound(picks.last()) ? picks.last() : null;
        view.layout(width, height - view.tall(session.tall, height), height, drag.still());
        float now = time + (running ? partial : 0);
        if (running) view.scale.follow(now);
        film.frame();
        boolean handles = veil.handles(), panels = veil.open(), scale = panels && !posing();
        veil.apply(this);
        steps.view.layout(width, height - 4);
        int bottom = steps.on() ? steps.view.top() : view.top();
        words.box.visible = words.wanted && scale;
        if (scale) picture.layout(this, CutBar.TOP, bottom, words, selected(), SceneKeys.path(track, key));
        else picture.whole(this);
        picture.window(g);
        if (posing()) {
            picture.joints.render(this, g, font, now, handles && !running, panels, mx, my);
            poses.show();
            super.render(g, mx, my, partial);
        } else if (handles) picture.render(g, font, track, now, busy() ? -99 : mx, my);
        if (scale) {
            bar.show(true, !steps.on(), view.top());
            bar.back(g, width, !steps.on(), view.top());
            CutView.Hit on = running || busy() || drag.still() ? CutView.NOTHING : view.at(mx, my, picks);
            drag.over(on, mx, my);
            if (steps.on()) steps.view.render(g, mx, my);
            else look.render(g, font, now, picks, on);
            words.back(g);
            super.render(g, mx, my, partial);
            words.hint(g);
            picture.panels(g, font, mx, my);
            drag.render(g, font);
            if (steps.words.visible) steps.words.render(g, mx, my, partial);
        }
        if (handles) picture.told(g, font, told, mx, my);
        veil.render(g, font, width, scale ? 4 : 7, true, scale, mx, my);
        box.render(g, font, mx, my, Math.min(width - 10, 320), bottom - 4);
        menu.render(g, font, mx, my);
        right.render(g, font, mx, my);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {} // the world is what is edited
}
