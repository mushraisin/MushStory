package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.CutMenu.Line;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

/** What is done to picked keys of a scene, by a key or from the menu of the right button (D184). */
final class CutKeys {
    private static final int SHOT = 60; // how long a shot after the last one is, in ticks
    private final TimelineScreen s;

    CutKeys(TimelineScreen s) {
        this.s = s;
    }

    private JsonObject doc() {
        return s.tree.doc;
    }

    private static String t(String key, Object... with) {
        return I18n.get("mce.editor.cut." + key, with);
    }

    // --- what is done ---

    void copy() {
        if (s.picks.empty()) return;
        s.session.clip = CutEdit.copy(doc(), s.picks);
        s.told.say(t("told.copied", s.picks.size()));
    }

    void cut() {
        if (s.picks.empty()) return;
        s.session.clip = CutEdit.copy(doc(), s.picks);
        delete();
    }

    void delete() {
        int n = s.picks.size();
        if (n == 0) return;
        s.history.remember(s.tree);
        CutEdit.delete(doc(), s.picks);
        s.edited();
        s.told.say(t("told.deleted", n), t("told.back"), () -> undo(false));
    }

    void paste(int time) {
        CutEdit.Clip clip = s.session.clip;
        if (clip == null || clip.keys().isEmpty()) return;
        s.history.remember(s.tree);
        String onto = Suggest.bodies(s.tree).stream().anyMatch(o -> o.value().equals(s.view.picked)) ? s.view.picked : null;
        s.picks.only(CutEdit.paste(doc(), clip, time, onto));
        CutEdit.settle(doc(), s.picks);
        s.edited();
    }

    /** The same once more right after itself. */
    void twice() {
        if (s.picks.empty()) return;
        CutEdit.Clip clip = CutEdit.copy(doc(), s.picks), had = s.session.clip;
        int from = Shots.time(clip.keys().getFirst().key()), at = from + CutEdit.length(doc(), s.picks);
        Shots.Shot shot = s.shot();
        if (shot != null) { // a shot takes the second half of itself for the new one
            shot(shot.from() + (shot.till() - shot.from()) / 2);
            return;
        }
        s.session.clip = clip;
        paste(at);
        s.session.clip = had;
    }

    void all() {
        List<JsonObject> all = new ArrayList<>();
        for (CutRows.Row r : s.view.rows.all()) all.addAll(r.keys());
        s.picks.only(all);
    }

    void undo(boolean again) {
        List<int[]> had = s.picks.places(doc());
        if (!(again ? s.history.redo(s.tree) : s.history.undo(s.tree))) return;
        s.picks.at(doc(), had);
        s.edited();
        s.told.none();
    }

    /**
     * A new shot with what is seen now: from this moment on, or after all the others when a shot begins right here.
     * A free look at such a moment is more likely meant for that very shot, so it takes it over and offers the other.
     */
    void shot(int time) {
        boolean first = Shots.track(doc()) < 0;
        s.need(() -> {
            boolean own = s.eye().free();
            ShotKeys.View seen = s.eye().seen(), film = own || time == s.time ? seen : s.eye().film(time);
            ShotKeys.View now = film == null ? seen : film;
            Shots.Shot here = first ? null : Shots.at(doc(), time);
            s.history.remember(s.tree);
            if (here == null || here.from() != time) begin(first ? 0 : time, now, own, first ? "first_shot" : "shot");
            else if (!own) atEnd(now);
            else {
                begin(time, now, true, "");
                s.told.say(t("told.shot.over", here.number()), t("told.shot.end"), () -> {
                    undo(false);
                    s.history.remember(s.tree);
                    atEnd(now);
                });
            }
        });
    }

    private void atEnd(ShotKeys.View now) {
        int end = SceneKeys.duration(doc());
        SceneKeys.duration(doc(), end + SHOT);
        begin(end, now, true, "shot.last");
    }

    private void begin(int time, ShotKeys.View now, boolean still, String told) {
        if (SceneKeys.duration(doc()) - time < 20) SceneKeys.duration(doc(), time + SHOT); // long enough to be seen
        s.picks.only(Shots.begin(doc(), time, now));
        // a view of its own has nothing to do with where the camera went before
        if (still) Shots.still(doc(), Shots.with(doc(), s.picks.last()));
        s.eye().free(false);
        s.edited();
        s.seek(time);
        if (!told.isEmpty()) s.told.say(t("told." + told));
    }

    /** A key of what is picked at the time mark, which changes nothing yet. */
    void here() {
        s.need(() -> {
            Shots.Shot shot = s.shot();
            if (shot != null && s.time > shot.from() && s.time < shot.till()) {
                ShotKeys.View v = s.eye().film(s.time);
                if (v == null) return;
                s.history.remember(s.tree);
                int track = Shots.track(doc());
                s.picks.only(SceneKeys.key(doc(), track, ShotKeys.at(doc(), track, s.time, v)));
            } else {
                String who = s.view.picked;
                int sky = who.isEmpty() && s.track >= 0 && SceneClip.text(SceneKeys.track(doc(), s.track), "type").equals("sky") ? s.track : -1;
                if (sky >= 0) s.picture.sky.here(sky);
                else if (HeavenKeys.planet(doc(), who) >= 0) s.picture.planet.here(who);
                int track = s.adds.track(who);
                if (track < 0) return;
                s.history.remember(s.tree);
                s.picks.only(s.picture.here(track, s.view.picked, HereKeys.thing(doc(), track)));
            }
            s.edited();
            s.told.say(t("told.here", Card.number(s.time / 20.0)));
        });
    }

    private void room(int at, int by) {
        s.history.remember(s.tree);
        CutEdit.room(doc(), at, by);
        s.edited();
    }

    // --- keys ---

    /** @return whether the key means something here */
    boolean press(int code, int mods) {
        if ((mods & GLFW.GLFW_MOD_CONTROL) != 0) return ctrl(code, mods);
        int step = (mods & GLFW.GLFW_MOD_SHIFT) != 0 ? 1 : 5;
        switch (code) {
            case GLFW.GLFW_KEY_SPACE -> s.togglePlay();
            case GLFW.GLFW_KEY_K -> here();
            case GLFW.GLFW_KEY_C -> {
                if (s.view.loud != null) split(s.view.loud, s.time);
                else shot(s.time);
            }
            case GLFW.GLFW_KEY_V -> s.look(!s.eye().free());
            case GLFW.GLFW_KEY_N -> s.step();
            case GLFW.GLFW_KEY_P -> s.acts.pose();
            case GLFW.GLFW_KEY_T -> s.acts.thing();
            case GLFW.GLFW_KEY_F -> s.adds.near();
            case GLFW.GLFW_KEY_INSERT -> s.offer(TimelineScreen.NONE, "tracks");
            case GLFW.GLFW_KEY_TAB -> s.view.rows.turn(s.view.picked);
            case GLFW.GLFW_KEY_HOME -> s.seek(0);
            case GLFW.GLFW_KEY_END -> s.seek(SceneKeys.duration(doc()));
            case GLFW.GLFW_KEY_LEFT -> s.seek(s.time - step);
            case GLFW.GLFW_KEY_RIGHT -> s.seek(s.time + step);
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE -> delete();
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean ctrl(int code, int mods) {
        switch (code) {
            case GLFW.GLFW_KEY_S -> s.save();
            case GLFW.GLFW_KEY_A -> all();
            case GLFW.GLFW_KEY_C -> copy();
            case GLFW.GLFW_KEY_X -> cut();
            case GLFW.GLFW_KEY_V -> paste(s.time);
            case GLFW.GLFW_KEY_D -> twice();
            case GLFW.GLFW_KEY_Z -> undo((mods & GLFW.GLFW_MOD_SHIFT) != 0);
            case GLFW.GLFW_KEY_Y -> undo(true);
            default -> {
                return false;
            }
        }
        return true;
    }

    // --- the menu ---

    /** @param time the moment under the mouse */
    /** A new point on the line of loudness of the picked sound. */
    void point(int time) {
        s.history.remember(s.tree);
        SoundLine.add(s.view.loud, time);
        s.edited();
    }

    private void sound(List<Line> out, int time) {
        JsonObject key = s.view.loud;
        SoundLine.Hold h = s.view.held;
        boolean over = h != null && h.grip() == SoundLine.Grip.POINT;
        out.add(over ? new Line(Icon.CROSS, t("line.drop"), "", () -> {
            s.history.remember(s.tree);
            SoundLine.drop(key, h.number());
            s.edited();
        }) : new Line(Icon.PLUS, t("line.add"), t("line.twice"), () -> point(time)));
        if (!SoundLine.levels(key).isEmpty()) out.add(new Line(Icon.CROSS, t("line.none"), "", () -> {
            s.history.remember(s.tree);
            key.remove("levels");
            s.edited();
        }));
        out.add(new Line(Icon.SCISSORS, t("line.split"), "C", () -> split(key, time)));
        out.add(Line.GAP);
    }

    /** One sound becomes two, so that one part can be moved, left out or changed for itself. */
    private void split(JsonObject key, int time) {
        int from = Shots.time(key);
        if (time <= from + 1 || time >= CutEdit.end(key) - 1) return;
        s.history.remember(s.tree);
        int track = s.picks.place(doc())[0];
        JsonObject second = key.deepCopy();
        SceneKeys.keys(doc(), track).add(second);
        CutEdit.from(doc(), track, second, time);
        second.remove("fadeIn");
        CutEdit.till(key, time);
        key.remove("fadeOut");
        s.picks.only(second);
        s.picked();
        s.edited();
    }

    List<Line> menu(CutView.Hit on, int time) {
        List<Line> out = new ArrayList<>();
        boolean clip = s.session.clip != null && !s.session.clip.keys().isEmpty();
        switch (on.on()) {
            case NAME, ARROW, PLUS -> name(out, on.row());
            case ITEM, LEFT, RIGHT, SHOT, BORDER, LINE -> {
                if (on.item() != null && on.item().key() == s.view.loud) sound(out, time);
                if (on.shot() != null) out.add(new Line(Icon.SCISSORS, t("menu.split"), "C", () -> split(time)));
                out.add(new Line(Icon.COPY, t("menu.copy"), "Ctrl+C", this::copy));
                out.add(new Line(Icon.SCISSORS, t("menu.cut"), "Ctrl+X", this::cut));
                out.add(new Line(Icon.NEXT, t("menu.twice"), "Ctrl+D", this::twice));
                out.add(new Line(Icon.TRASH, t("menu.delete"), "Del", this::delete));
                out.add(Line.GAP);
                if (s.picks.size() == 1) out.add(new Line(Icon.FIELD, t("menu.fields"), "", s::editKey));
            }
            default -> {
                if (on.row() != null) out.add(new Line(Icon.PLUS, t("menu.add"), "", () -> {
                    s.seek(time);
                    s.adds.plus(on.row());
                }));
                if (clip) out.add(new Line(Icon.COPY, t("menu.paste"), "Ctrl+V", () -> paste(time)));
                out.add(new Line(Icon.CHECK, t("menu.all"), "Ctrl+A", this::all));
                out.add(Line.GAP);
                out.add(new Line(Icon.PLUS, t("menu.room"), "", () -> room(time, 20)));
                out.add(new Line(Icon.CROSS, t("menu.no_room"), "", () -> room(time, -20)));
                out.add(new Line(Icon.END, t("menu.end"), "", () -> {
                    s.history.remember(s.tree);
                    SceneKeys.duration(doc(), time);
                    s.edited();
                }));
            }
        }
        if (on.on() == CutView.On.NAME) return out;
        out.add(new Line(Icon.PLAY, t("menu.play"), "", () -> {
            s.seek(time);
            s.togglePlay();
        }));
        out.add(new Line(Icon.START, t("menu.test"), "", () -> s.test(time)));
        return out;
    }

    private void split(int time) {
        s.seek(time);
        Shots.Shot at = Shots.at(doc(), time);
        ShotKeys.View v = s.eye().film(time);
        if (at == null || time <= at.from()) return;
        s.history.remember(s.tree);
        int track = Shots.track(doc());
        JsonObject k = SceneKeys.key(doc(), track, ShotKeys.at(doc(), track, time, v == null ? s.eye().seen() : v));
        k.addProperty("cut", true);
        s.picks.only(Shots.with(doc(), k).keys());
        s.edited();
    }

    private void name(List<Line> out, CutRows.Row r) {
        if (r == null) return;
        out.add(new Line(Icon.PLUS, t("menu.add"), "", () -> s.adds.plus(r)));
        out.add(new Line(Icon.CHECK, t("menu.row"), "", () -> s.picks.only(s.adds.keys(r))));
        out.add(new Line(Icon.EYE, t(r.muted() ? "menu.on" : "menu.off"), "", () -> s.adds.mute(r)));
        out.add(Line.GAP);
        boolean body = r.kind() == CutRows.Kind.BODY && !r.who().equals("player");
        boolean thing = r.kind() == CutRows.Kind.THING || r.kind() == CutRows.Kind.PLANET;
        if (body || thing) out.add(new Line(Icon.TRASH, t("menu.away"), "", () -> s.adds.away(r.who())));
        else out.add(new Line(Icon.TRASH, t("menu.empty"), "", () -> {
            s.picks.only(s.adds.keys(r));
            delete();
        }));
    }
}
