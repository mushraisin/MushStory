package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** What can be done with a thing of a scene from this moment on, in the right column (D184). */
final class ThingCard {
    private final TimelineScreen s;
    final Card card = new Card();
    final StruckCard struck;

    ThingCard(TimelineScreen s) {
        this.s = s;
        struck = new StruckCard(s);
    }

    private static String t(String key, Object... with) {
        return I18n.get("mce.editor.cut.thing." + key, with);
    }

    private JsonObject doc() {
        return s.tree.doc;
    }

    private static String text(JsonObject key, String field) {
        return key == null ? "" : SceneClip.text(key, field);
    }

    /** The key that says how the thing is now, or null. */
    private JsonObject now(int track) {
        JsonObject out = null;
        for (var e : SceneKeys.keys(doc(), track))
            if (out == null || SceneKeys.number(e.getAsJsonObject(), "t") <= s.time) out = e.getAsJsonObject();
        return out;
    }

    /** @param id the thing, or empty for none */
    void layout(int left, int top, String id) {
        int track = id.isEmpty() ? -1 : s.adds.track(id);
        JsonObject now = track < 0 ? null : now(track);
        if (now == null) {
            card.none();
            return;
        }
        String holds = text(now, "on");
        boolean hidden = now.has("hidden") && now.get("hidden").getAsBoolean();
        card.begin(left, top, Script.who(s.tree, id), Icon.THING);
        card.keep(() -> twice(id), () -> s.adds.away(id), () -> s.history.remember(s.tree));
        card.tile(Icon.MOVE, t("move"), false, () -> {
            s.keys.here();
            s.told.say(t("move.told"));
        });
        if (holds.isEmpty()) card.tile(Step.Does.TAKE.icon, t("hand"), false, () -> s.offers.body(who -> hand(id, who)));
        else card.tile(Icon.PUT, t("free"), false, () -> free(id, holds));
        card.tile(Icon.EYE, t(hidden ? "show" : "hide"), hidden, () -> hide(track, id, !hidden));
        JsonObject prop = prop(id);
        boolean live = text(doc(), "mode").equals("live");
        if (prop != null && live) struck.tile(card, prop);
        if (prop != null && prop.has("blocks")) {
            if (live) solid(prop);
            breaks(track, id, prop);
        }
        if (!holds.isEmpty()) card.line(t("holds", Script.who(s.tree, holds)));
        double size = size(now);
        card.slider(t("size"), Card.number(size), Math.sqrt(size / 4), p -> size(track, id, Math.max(0.1, p * p * 4)));
        if (prop != null && live) struck.sliders(card, prop);
        card.end();
    }

    /** In a file it is one number for all sides, or three. */
    static double size(JsonObject key) {
        JsonElement e = key.get("scale");
        if (e == null || e.isJsonNull()) return 1;
        return (e.isJsonArray() ? e.getAsJsonArray().get(0) : e).getAsDouble();
    }

    private JsonObject prop(String id) {
        for (var e : doc().getAsJsonArray("props"))
            if (text(e.getAsJsonObject(), "id").equals(id)) return e.getAsJsonObject();
        return null;
    }

    /** In a live event it may really leave its place, and players stand on it (D276). */
    private void solid(JsonObject prop) {
        boolean on = prop.has("solid") && prop.get("solid").getAsBoolean();
        card.tile(Icon.WALK, t("solid"), on, () -> {
            s.history.remember(s.tree);
            if (on) prop.remove("solid");
            else prop.addProperty("solid", true);
            s.edited();
            s.told.say(t(on ? "solid.off" : "solid.on"));
        });
        if (!on) return;
        String after = prop.has("after") ? text(prop, "after") : "back";
        card.choice(t("after"), EditorText.value("after", after), () -> s.box.open(
                List.of("back", "lands", "gone").stream().map(w -> new Suggest.Option(w, EditorText.value("after", w))).toList(),
                o -> {
                    s.history.remember(s.tree);
                    prop.addProperty("after", o.value());
                    s.edited();
                }));
    }

    /** A piece of the world goes to pieces (D186): how, and how far it has come at the time mark. */
    private void breaks(int track, String id, JsonObject prop) {
        card.tile(Icon.BREAK, t("break"), false, () -> {
            int from = s.time, till = Math.min(SceneKeys.duration(doc()), from + 100);
            if (till - from < 10) {
                s.told.say(I18n.get("mce.editor.cut.planet.goes.no_time"));
                return;
            }
            s.history.remember(s.tree);
            here(track, id).addProperty("ease", "linear");
            s.changed();
            s.seek(till);
            here(track, id).addProperty("apart", 1);
            s.edited();
            s.told.say(t("break.told", Card.number(from / 20.0), Card.number(till / 20.0)));
        });
        String way = prop.has("breaks") ? text(prop, "breaks") : "up";
        card.choice(t("breaks"), EditorText.value("breaks", way), () -> s.box.open(
                List.of("up", "fall", "blast").stream().map(w -> new Suggest.Option(w, EditorText.value("breaks", w))).toList(),
                o -> {
                    s.history.remember(s.tree);
                    prop.addProperty("breaks", o.value());
                    s.edited();
                }));
        double apart = s.line() == null
                ? 0
                : s.line().props().key(id, s.time).map(k -> k.apart()).orElse(0.0);
        card.slider(t("apart"), String.valueOf(Math.round(apart * 100)), apart, p -> {
            KeyCard.put(here(track, id), "apart", Math.round(p * 100) / 100.0, 0);
            s.changed();
        });
    }

    /** The key at the time mark, made when there is none; it is the picked one then. */
    private JsonObject here(int track, String id) {
        JsonObject k = s.picture.here(track, id, true);
        s.picks.only(k);
        return k;
    }

    private void hand(String id, String who) {
        s.history.remember(s.tree);
        new StepBody(doc()).hand(id, who, s.time);
        picked(id);
        s.told.say(t("holds", Script.who(s.tree, who)));
    }

    /** It lies on the ground under the hand that let it go. */
    private void free(String id, String who) {
        s.history.remember(s.tree);
        StepBody bodies = new StepBody(doc());
        V3 at = bodies.place(id, s.time);
        bodies.lay(id, new V3(at.x(), bodies.at(who, s.time).pos().y(), at.z()), s.time);
        picked(id);
        s.told.say(t("free.told"));
    }

    /** The key made at the time mark is picked. */
    private void picked(String id) {
        int track = s.adds.track(id);
        s.picks.only(SceneKeys.key(doc(), track, SceneKeys.keyAt(doc(), track, s.time)));
        s.edited();
    }

    private void hide(int track, String id, boolean on) {
        s.history.remember(s.tree);
        JsonObject k = here(track, id);
        if (on) k.addProperty("hidden", true);
        else k.remove("hidden");
        s.edited();
        s.told.say(t(on ? "hide.told" : "show.told", Card.number(s.time / 20.0)));
    }

    /** The whole time the same: something that grows is made with a key and its fields. */
    private void size(int track, String id, double to) {
        double v = Math.round(to * 20) / 20.0;
        JsonObject only = s.picks.size() == 1 && track == s.track ? s.picks.last() : null;
        for (var e : SceneKeys.keys(doc(), track)) {
            JsonObject k = e.getAsJsonObject();
            if (only != null && only != k) continue;
            if (v == 1) k.remove("scale");
            else k.add("scale", SceneKeys.vec(v, v, v));
        }
        s.changed();
    }

    /** One more of the same, a step aside. */
    private void twice(String id) {
        s.history.remember(s.tree);
        List<String> had = new ArrayList<>();
        JsonArray props = doc().getAsJsonArray("props");
        JsonObject like = null;
        for (var e : props) {
            had.add(text(e.getAsJsonObject(), "id"));
            if (had.getLast().equals(id)) like = e.getAsJsonObject();
        }
        if (like == null) return;
        String base = id.replaceAll("_?\\d+$", ""), name = base;
        for (int n = 2; had.contains(name); n++) name = base + "_" + n;
        JsonObject prop = like.deepCopy(), track = SceneKeys.track(doc(), s.adds.track(id)).deepCopy();
        prop.addProperty("id", name);
        props.add(prop);
        track.addProperty("target", name);
        for (var e : track.getAsJsonArray("keys")) {
            JsonObject k = e.getAsJsonObject();
            if (k.has("on") || !k.has("pos")) continue;
            JsonArray p = k.getAsJsonArray("pos");
            k.add("pos", SceneKeys.vec(p.get(0).getAsDouble() + 1, p.get(1).getAsDouble(), p.get(2).getAsDouble()));
        }
        SceneKeys.tracks(doc()).add(track);
        s.edited();
        s.row(name);
        s.told.say(t("twice.told"));
    }
}
