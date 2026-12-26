package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.editor.Step.Does;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What steps a scene was made of (D121), kept in its "editor" part, so a step can be changed or taken out as a whole.
 * A note knows its keys by their track and time. What was changed by hand since is left alone.
 */
final class StepNotes {
    private StepNotes() {}

    static JsonArray all(JsonObject scene) {
        JsonElement e = scene.get("editor");
        if (e == null || !e.isJsonObject() || !e.getAsJsonObject().has("steps")) return new JsonArray();
        return e.getAsJsonObject().getAsJsonArray("steps");
    }

    static JsonObject get(JsonObject scene, int i) {
        return all(scene).get(i).getAsJsonObject();
    }

    static int from(JsonObject note) {
        return SceneKeys.number(note, "from");
    }

    static int till(JsonObject note) {
        return SceneKeys.number(note, "till");
    }

    /** The first step that begins at a moment or later. */
    static int after(JsonObject scene, int time) {
        int i = 0;
        while (i < all(scene).size() && from(get(scene, i)) < time) i++;
        return i;
    }

    static boolean is(JsonObject note, String flag) {
        return note.has(flag) && note.get(flag).getAsBoolean();
    }

    /** All keys that are in the scene now, to tell later which ones are new. */
    static Set<JsonObject> keys(JsonObject scene) {
        Set<JsonObject> out = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var k : SceneKeys.keys(scene, t)) out.add(k.getAsJsonObject());
        return out;
    }

    /** Writes a step down; {@code before}: the keys that were there without it. Returns its place in the list. */
    static int add(
            JsonObject scene,
            Step s,
            int from,
            int till,
            boolean together,
            boolean camera,
            Set<JsonObject> before,
            int at) {
        JsonObject n = new JsonObject();
        n.addProperty("does", s.does().id());
        if (!s.who().isEmpty()) n.addProperty("who", s.who());
        if (!s.to().isEmpty()) n.addProperty("to", s.to());
        if (!s.with().isEmpty()) n.addProperty("with", s.with());
        if (s.at() != null) {
            n.add("pos", vec(s.at().pos()));
            if (s.at().front() != null) n.add("front", vec(s.at().front()));
            n.addProperty("yaw", s.at().yaw());
        }
        n.addProperty("from", from);
        n.addProperty("till", till);
        if (together) n.addProperty("together", true);
        if (!camera) n.addProperty("camera", false);
        JsonObject keys = new JsonObject();
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var e : SceneKeys.keys(scene, t)) {
                JsonObject k = e.getAsJsonObject();
                if (before.contains(k) || SceneKeys.number(k, "t") < from) continue; // where one stands at first
                String of = of(SceneKeys.track(scene, t), k);
                if (!keys.has(of)) keys.add(of, new JsonArray());
                keys.getAsJsonArray(of).add(SceneKeys.number(k, "t") - from);
            }
        n.add("keys", keys);
        n.addProperty("sum", sum(scene, n));
        return insert(scene, n, at);
    }

    private static int insert(JsonObject scene, JsonObject note, int at) {
        if (!scene.has("editor") || !scene.get("editor").isJsonObject()) scene.add("editor", new JsonObject());
        JsonObject editor = scene.getAsJsonObject("editor");
        if (!editor.has("steps")) editor.add("steps", new JsonArray());
        List<JsonElement> all = new ArrayList<>(all(scene).asList());
        if (at < 0) {
            at = 0;
            while (at < all.size() && from(all.get(at).getAsJsonObject()) <= from(note)) at++;
        }
        all.add(at, note);
        JsonArray list = new JsonArray();
        all.forEach(list::add);
        editor.add("steps", list);
        return at;
    }

    static void forget(JsonObject scene, int i) {
        all(scene).remove(i);
        if (!all(scene).isEmpty()) return;
        scene.getAsJsonObject("editor").remove("steps");
        if (scene.getAsJsonObject("editor").isEmpty()) scene.remove("editor");
    }

    private static JsonArray vec(V3 v) {
        return SceneKeys.vec(v.x(), v.y(), v.z());
    }

    /** What a key is about, without its time. */
    private static String of(JsonObject track, JsonObject key) {
        StringBuilder s = new StringBuilder(track.get("type").getAsString());
        if (track.has("target")) s.append(' ').append(track.get("target").getAsString());
        if (key.has("part")) s.append(" part");
        for (String f : new String[] {"action", "actor"})
            if (key.has(f) && key.get(f).isJsonPrimitive())
                s.append(' ').append(key.get(f).getAsString());
        return s.toString();
    }

    private static boolean has(JsonObject note, JsonObject track, JsonObject key) {
        JsonArray at = note.getAsJsonObject("keys").getAsJsonArray(of(track, key));
        if (at == null) return false;
        int t = SceneKeys.number(key, "t") - from(note);
        for (var e : at) if (e.getAsInt() == t) return true;
        return false;
    }

    /** The keys of a step that are still there: track and key. */
    static List<int[]> find(JsonObject scene, JsonObject note) {
        List<int[]> out = new ArrayList<>();
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (int k = 0; k < SceneKeys.keys(scene, t).size(); k++)
                if (has(note, SceneKeys.track(scene, t), SceneKeys.key(scene, t, k))) out.add(new int[] {t, k});
        return out;
    }

    /** Whether anything of the step is left in the scene; a pause has nothing to lose. */
    static boolean lives(JsonObject scene, JsonObject note) {
        return note.getAsJsonObject("keys").isEmpty() || !find(scene, note).isEmpty();
    }

    /** Whether the keys are as they were made. */
    static boolean untouched(JsonObject scene, JsonObject note) {
        return note.has("sum") && note.get("sum").getAsInt() == sum(scene, note);
    }

    private static int sum(JsonObject scene, JsonObject note) {
        int out = 0;
        for (int[] at : find(scene, note)) out += sum(SceneKeys.key(scene, at[0], at[1])) + 1;
        return out;
    }

    /** The same for a number however it was written down; words may be written later and do not count. */
    private static int sum(JsonElement e) {
        int out = 0;
        if (e.isJsonObject()) {
            for (Map.Entry<String, JsonElement> f : e.getAsJsonObject().entrySet())
                if (!f.getKey().equals("t") && !f.getKey().equals("text"))
                    out += f.getKey().hashCode() * 31 ^ sum(f.getValue());
        } else if (e.isJsonArray()) {
            for (var x : e.getAsJsonArray()) out = out * 31 + sum(x);
        } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            out = (int) Math.round(e.getAsDouble() * 50);
        } else out = e.toString().hashCode();
        return out;
    }

    /** Takes the keys of a step out. Where a body stood when it began stays: the steps after it need it. */
    static void clear(JsonObject scene, JsonObject note) {
        List<int[]> all = find(scene, note);
        for (int i = all.size() - 1; i >= 0; i--) {
            int t = all.get(i)[0], k = all.get(i)[1];
            boolean first = k == 0 && SceneKeys.keys(scene, t).size() > 1;
            String type = SceneKeys.track(scene, t).get("type").getAsString();
            if (first && (type.equals("actor") || type.equals("prop"))) continue;
            SceneKeys.remove(scene, t, k);
        }
    }

    /** What begins at a moment or later goes on later; a step that is cut by it becomes longer. */
    static void shift(JsonObject scene, int at, int by) {
        for (var e : all(scene)) {
            JsonObject n = e.getAsJsonObject();
            int from = from(n), till = till(n);
            if (till > at) n.addProperty("till", till + by);
            if (from >= at) n.addProperty("from", from + by);
            else if (till > at)
                for (var keys : n.getAsJsonObject("keys").entrySet()) {
                    JsonArray list = keys.getValue().getAsJsonArray();
                    for (int i = 0; i < list.size(); i++) {
                        int t = list.get(i).getAsInt();
                        if (from + t >= at) list.set(i, new com.google.gson.JsonPrimitive(t + by));
                    }
                }
        }
    }

    /** A key was dragged in time: it still belongs to its step. */
    static void moved(JsonObject scene, int track, JsonObject key, int to) {
        String of = of(SceneKeys.track(scene, track), key);
        int was = SceneKeys.number(key, "t");
        for (var e : all(scene)) {
            JsonObject n = e.getAsJsonObject();
            JsonArray list = n.getAsJsonObject("keys").getAsJsonArray(of);
            if (list == null) continue;
            for (int i = 0; i < list.size(); i++)
                if (list.get(i).getAsInt() == was - from(n)) {
                    list.set(i, new com.google.gson.JsonPrimitive(to - from(n)));
                    n.addProperty("sum", 0); // the author wants it so
                    return;
                }
        }
    }

    /** The text of the story the step says, or null. */
    static String text(JsonObject scene, JsonObject note) {
        for (int[] at : find(scene, note)) {
            JsonObject k = SceneKeys.key(scene, at[0], at[1]);
            boolean line =
                    SceneKeys.track(scene, at[0]).get("type").getAsString().equals("subtitle");
            if (line && k.has("text")) return k.get("text").getAsString();
        }
        return null;
    }

    static Step step(JsonObject scene, JsonObject note, Map<String, String> texts) {
        Step.Spot spot = !note.has("pos")
                ? null
                : new Step.Spot(
                        StepShots.vec(note, "pos"),
                        note.has("front") ? StepShots.vec(note, "front") : null,
                        note.get("yaw").getAsDouble());
        String key = text(scene, note), words = key == null ? "" : texts.getOrDefault(key, "");
        return new Step(
                Does.valueOf(note.get("does").getAsString().toUpperCase(Locale.ROOT)),
                word(note, "who"),
                word(note, "to"),
                spot,
                word(note, "with"),
                words.equals("...") ? "" : words);
    }

    private static String word(JsonObject note, String field) {
        return note.has(field) ? note.get(field).getAsString() : "";
    }
}
