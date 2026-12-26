package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.V3;
import dev.mce.editor.Step.Does;
import dev.mce.editor.Step.Need;
import dev.mce.runtime.npc.Uses;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * "A step" (D120), in the place of the time scale: who, does what, to whom. The picture above plays it over and over
 * before it is in the scene.
 */
final class StepPanel {
    /** Before and after a step it is seen a little of what is around it. */
    private static final int LEAD = 6, TRAIL = 16;

    /** What the screen does for the panel. */
    interface Host {
        void shown();

        void added(StepMaker.Made made, boolean words);

        void closed(int time);

        void somebody();

        void thing();

        String showPlace(java.util.function.Consumer<PointOut.Mark> then);
    }

    record Row(String value, String label, Icon icon) {}

    private final DocTree tree;
    final EditorSession session;
    private final ScenePlace place;
    final SuggestBox box;
    final Host host;

    WordsBox words;
    final StepView view;
    final StepList list;
    boolean on, camera = true, together;
    private boolean ask;
    /** Steps are put to the end of the scene. */
    private boolean end;

    Does does = Does.SAY;
    String who = "", to = "", item = "", gesture = "nod";
    Step.Spot at;
    int firstTo;
    int time;
    /** The scene with the step in it, as it is tried now, and its words. */
    private JsonObject trial;

    private Map<String, String> texts = Map.of();
    private StepMaker.Made made;

    StepPanel(DocTree tree, EditorSession session, ScenePlace place, SuggestBox box, Host host) {
        this.tree = tree;
        this.session = session;
        this.place = place;
        this.box = box;
        this.host = host;
        wide(110);
        view = new StepView(this, Minecraft.getInstance().font);
        list = new StepList(this, tree);
    }

    void wide(int w) {
        words = WordsBox.wide(words, w, 3 * 9 + 2 * WordsBox.PAD, () -> {
            told = "";
            if (on) tries();
        });
    }

    /** Once after the panel is opened, or "says" is picked: the words come next. */
    boolean asks() {
        boolean now = ask && does == Does.SAY;
        ask = false;
        return now;
    }

    boolean on() {
        return on;
    }

    /** Opens at a moment; at the very beginning it goes on after the last step. */
    void open(int time) {
        on = true;
        ask = true;
        camera = blank() || !filmed(); // a camera the author has set is theirs
        list.check();
        this.time = time > 0 ? time : StepMaker.lastKey(blank() ? new JsonObject() : tree.doc);
        List<Row> all = bodies();
        if (all.stream().noneMatch(r -> r.value.equals(who)))
            who = all.size() > 1 ? all.get(1).value : all.get(0).value;
        other();
        tries();
    }

    void close() {
        on = false;
        trial = null;
        words.setFocused(false);
        host.closed(Math.min(time, SceneKeys.duration(tree.doc)));
    }

    void refresh() {
        list.check();
        int last = StepMaker.lastKey(tree.doc);
        if (time > 0
                || !StepNotes.all(tree.doc).isEmpty()) // somebody came in before the first step: it is still the first
        time = end ? last : Math.min(time, last); // the last step was taken back
        other();
        tries();
    }

    /** A step that is there, to be changed. */
    void load(Step s, int time, boolean camera, boolean together) {
        does = s.does();
        who = s.who().isEmpty() ? who : s.who();
        to = s.to();
        at = s.at();
        if (does.needs(Need.GESTURE)) gesture = s.with();
        else item = s.with();
        this.time = time;
        this.camera = camera;
        this.together = together;
        ask = does == Does.SAY;
        words.setValue(s.words()); // tries it
        tries();
    }

    void fresh(int time) {
        this.time = time;
        at = null;
        together = false;
        words.setValue("");
        ask = true;
        other();
        tries();
    }

    /** Whether the scene has only the empty line every new one begins with. */
    /** Whether some shot was made by hand and not by a step. */
    private boolean filmed() {
        int track = Shots.track(tree.doc), made = 0;
        for (var n : StepNotes.all(tree.doc))
            for (int[] at : StepNotes.find(tree.doc, n.getAsJsonObject())) if (at[0] == track) made++;
        return track >= 0 && SceneKeys.keys(tree.doc, track).size() > made;
    }

    private boolean blank() {
        return SceneKeys.tracks(tree.doc).isEmpty() || Templates.untouched(tree.doc);
    }

    JsonObject trial() {
        return trial;
    }

    /** All words of the story, with those of the step that is tried. */
    Map<String, String> texts() {
        return on ? texts : tree.text;
    }

    int from() {
        return made == null ? time : Math.max(0, made.from() - LEAD);
    }

    int till() {
        return made == null ? time : made.till() + TRAIL;
    }

    Step step() {
        boolean spot = does.needs(Need.ANY) && !to.isEmpty();
        return new Step(
                does,
                who,
                does.may(Need.BODY) || does.needs(Need.ANY) || does.needs(Need.THING) ? to : "",
                spot || !(does.may(Need.PLACE) || does.needs(Need.ANY)) ? null : at,
                does.needs(Need.GESTURE) ? gesture : item,
                words.getValue().strip());
    }

    /** Puts the step into a copy of the scene, for the picture. */
    void tries() {
        end = time >= StepMaker.lastKey(tree.doc);
        trial = null;
        made = null;
        if (step().ready()) {
            trial = tree.doc.deepCopy();
            Map<String, String> all = new HashMap<>(tree.text);
            if (blank()) trial.remove("tracks");
            int[] n = {0};
            java.util.function.UnaryOperator<String> say = s -> {
                String key = "mce.step." + n[0]++;
                all.put(key, s);
                return key;
            };
            made = list.picked() ? list.change(trial, all, say) : put(trial, say);
            texts = all;
        } else texts = tree.text;
        host.shown();
    }

    private StepMaker.Made put(JsonObject scene, java.util.function.UnaryOperator<String> text) {
        return StepMaker.make(scene, step(), time, together, camera, this::free, text);
    }

    /** The part of a way in the scene without walls in the world. */
    double free(V3 from, V3 to) {
        Minecraft mc = Minecraft.getInstance();
        V3 a = place.frame().toWorld(from), b = place.frame().toWorld(to);
        Vec3 x = new Vec3(a.x(), a.y(), a.z());
        // what is looked at may lie in a block: a cup on the table
        for (int i = 0; i < 4 && !mc.level.getBlockState(BlockPos.containing(x)).isAir(); i++) x = x.add(0, 0.5, 0);
        Vec3 y = new Vec3(b.x(), b.y(), b.z());
        var hit = mc.level.clip(new ClipContext(x, y, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? 1 : x.distanceTo(hit.getLocation()) / x.distanceTo(y);
    }

    /** Into the scene for good. The next line belongs to the other one. */
    void add() {
        if (!step().ready()) return;
        Step step = step();
        String need = place.need(() -> {
            tree.history.remember(tree);
            int was = StepNotes.all(tree.doc).size(), i = list.now();
            if (list.picked()) {
                list.change(tree.doc, tree.text, s -> tree.newKey("text", s));
                list.after(i + 1 + StepNotes.all(tree.doc).size() - was, tree.text);
                list.fresh(StepMaker.lastKey(tree.doc));
                told = I18n.get("mce.editor.step.changed");
                return;
            }
            if (blank()) tree.doc.remove("tracks");
            StepMaker.Made m = put(tree.doc, s -> tree.newKey("text", s));
            tree.dirty = true;
            i = StepNotes.after(tree.doc, together ? Integer.MAX_VALUE : m.till());
            list.after(i, tree.text);
            boolean said = does == Does.SAY && !words.getValue().isBlank();
            if (!together) time = m.till();
            if (does == Does.SAY && !to.isEmpty() && isBody(to)) {
                String now = who;
                who = to;
                to = now;
            }
            at = null;
            words.setValue("");
            ask = true;
            tries();
            host.added(m, !said && (does == Does.SAY || !step.parts().isEmpty()));
        });
        if (!need.isEmpty()) told = need;
    }

    String told = "";

    // --- the lists ---

    String name(String id) {
        String s = Script.who(tree, id);
        return s.isEmpty() ? id : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    List<Row> bodies() {
        List<Row> out = new ArrayList<>();
        for (Suggest.Option o : Suggest.bodies(tree)) out.add(new Row(o.value(), name(o.value()), Icon.NPC));
        return out;
    }

    private boolean isBody(String id) {
        return Suggest.bodies(tree).stream().anyMatch(o -> o.value().equals(id));
    }

    /** Whom or what the step is about; the last ones ask for more. */
    List<Row> aims() {
        List<Row> out = new ArrayList<>();
        boolean any = does.needs(Need.ANY);
        if (does.needs(Need.GESTURE)) {
            out.addAll(StepMoves.rows(gesture));
            return out;
        }
        if (any || does.may(Need.BODY)) {
            for (Row r : bodies()) if (!r.value.equals(who)) out.add(r);
            if (does.may(Need.BODY)) out.add(new Row("+body", I18n.get("mce.editor.step.somebody"), Icon.PLUS));
        }
        if ((any || does.needs(Need.THING)) && tree.doc.has("props"))
            for (var e : tree.doc.getAsJsonArray("props")) {
                String id = e.getAsJsonObject().get("id").getAsString();
                if (!e.getAsJsonObject().has("light")) out.add(new Row(id, name(id), Icon.THING));
            }
        if (does.needs(Need.THING)) out.add(new Row("+thing", I18n.get("mce.editor.step.thing"), Icon.PLUS));
        if (any || does.may(Need.PLACE))
            out.add(new Row(
                    "+place", I18n.get(at == null ? "mce.editor.step.place" : "mce.editor.step.there"), Icon.POINTER));
        return out;
    }

    /** Somebody else for the third row, so a step is whole at once when there are only two. */
    void other() {
        List<Row> all = aims().stream().filter(r -> !r.value.startsWith("+")).toList();
        if (does.needs(Need.GESTURE)) return;
        if (all.stream().anyMatch(r -> r.value.equals(to))) return;
        to = all.isEmpty() || does.may(Need.PLACE) ? "" : all.get(0).value;
    }

    void aim(Row r) {
        switch (r.value) {
            case "+body" -> host.somebody();
            case "+thing" -> host.thing();
            case "+move" -> StepMoves.pick(session.known, MovesScreen.body(tree, who), gesture, with -> {
                gesture = with;
                tries();
            });
            case "+place" -> told = host.showPlace(this::shown);
            default -> {
                if (does.needs(Need.GESTURE)) gesture = r.value;
                else to = r.value.equals(to) && !does.needs(Need.BODY) && does == Does.SAY ? "" : r.value;
                at = null;
                tries();
            }
        }
    }

    /** A place shown in the world: a chair is sat down on, a table is laid on. */
    private void shown(PointOut.Mark m) {
        var level = Minecraft.getInstance().level;
        var f = place.frame();
        if (does == Does.SIT) {
            Vec3 front = Uses.before(level, m.block(), dev.mce.data.model.Errand.How.SIT, m.at());
            Uses.Spot s = Uses.sits(level, m.block(), front);
            at = new Step.Spot(local(s.pos()), local(front), s.yaw() - f.yaw());
        } else at = new Step.Spot(local(m.at()), null, 0);
        to = "";
        tries();
    }

    private V3 local(Vec3 v) {
        return place.frame().toLocal(new V3(v.x, v.y, v.z));
    }

    void who(String id) {
        String now = who;
        who = id;
        if (to.equals(who)) to = now;
        other();
        tries();
    }

    void pick(Does d) {
        does = d;
        ask = true;
        firstTo = 0;
        at = null;
        other();
        tries();
    }

    /** Enter puts it in, also from the words; Escape goes back to the time scale. */
    boolean key(int code, int scan, int mods) {
        if (!on) return false;
        if (code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER) {
            add();
            return true;
        }
        if (code == GLFW.GLFW_KEY_ESCAPE) {
            if (words.isFocused() && !words.getValue().isEmpty()) words.setFocused(false);
            else if (list.picked()) list.fresh(StepMaker.lastKey(tree.doc));
            else close();
            return true;
        }
        boolean undo = (code == GLFW.GLFW_KEY_Z || code == GLFW.GLFW_KEY_Y) // of the screen
                && (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (undo && words.getValue().isEmpty()) return false;
        if (words.isFocused()) return words.keyPressed(code, scan, mods) || true;
        if (code == GLFW.GLFW_KEY_DELETE && list.picked()) list.remove();
        return !undo && code != GLFW.GLFW_KEY_H;
    }
}
