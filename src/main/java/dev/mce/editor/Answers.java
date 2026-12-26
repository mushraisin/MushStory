package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Changes to a choice of the player inside a scene (D50): its answers, where each of them leads and what
 * the hand does while the cursor is near. Pure work on the document.
 */
final class Answers {
    /** Keys that answers get in turn. */
    private static final String[] KEYS = {"1", "2", "3", "4"};

    static final int MOST = KEYS.length, PATH = 60;

    private Answers() {}

    static boolean choice(JsonObject key) {
        return key != null
                && key.has("action")
                && key.get("action").getAsString().equals("control")
                && (!key.has("mode") || key.get("mode").getAsString().equals("choose"));
    }

    static boolean cursor(JsonObject key) {
        return key.has("cursor") && key.get("cursor").getAsBoolean();
    }

    static JsonArray of(JsonObject key) {
        if (!key.has("keys")) key.add("keys", new JsonArray());
        return key.getAsJsonArray("keys");
    }

    static JsonObject answer(JsonObject key, int i) {
        return of(key).get(i).getAsJsonObject();
    }

    static void add(JsonObject key, String text) {
        List<String> used = new ArrayList<>();
        of(key).forEach(a -> used.add(a.getAsJsonObject().get("key").getAsString()));
        for (String k : KEYS) {
            if (used.contains(k)) continue;
            JsonObject a = new JsonObject();
            a.addProperty("key", k);
            a.addProperty("text", text);
            of(key).add(a);
            return;
        }
    }

    /** Every answer of some choice in the scene says something. */
    static boolean written(DocTree tree) {
        for (int t = 0; t < SceneKeys.tracks(tree.doc).size(); t++)
            for (var k : SceneKeys.keys(tree.doc, t)) {
                JsonObject key = k.getAsJsonObject();
                if (!choice(key) || of(key).isEmpty()) continue;
                boolean all = true;
                for (var a : of(key)) {
                    var text = a.getAsJsonObject().get("text");
                    all &= text != null
                            && !tree.text
                                    .getOrDefault(text.getAsString(), "...")
                                    .equals("...");
                }
                if (all) return true;
            }
        return false;
    }

    // --- where it leads ---

    /** The mark an answer goes to, or empty when the scene just goes on or something else happens. */
    static String goes(JsonObject answer) {
        return answer.has("then") && answer.getAsJsonObject("then").has("go")
                ? answer.getAsJsonObject("then").get("go").getAsString()
                : "";
    }

    static void lead(JsonObject answer, String field, String to) {
        JsonObject then = answer.has("then") ? answer.getAsJsonObject("then") : new JsonObject();
        then.remove("go");
        then.remove("scene");
        if (!field.isEmpty()) then.addProperty(field, to);
        if (then.isEmpty()) answer.remove("then");
        else answer.add("then", then);
    }

    /**
     * A new way through the scene after all that is there: a mark, some room for keys, and the end. What
     * was before jumps over it. Returns the name of the mark.
     */
    static String path(JsonObject scene) {
        int over = SceneKeys.duration(scene), way = 1;
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++) {
            JsonArray keys = SceneKeys.keys(scene, t);
            for (int i = keys.size() - 1; i >= 0; i--) {
                JsonObject k = keys.get(i).getAsJsonObject();
                if (!mark(k, "end")) continue;
                over = SceneKeys.number(k, "t");
                keys.remove(i);
            }
        }
        while (has(scene, "path_" + way)) way++;
        int track = SceneKeys.find(scene, "event");
        if (track < 0) {
            JsonObject made = new JsonObject();
            made.addProperty("type", "event");
            SceneKeys.tracks(scene).add(made);
            track = SceneKeys.tracks(scene).size() - 1;
        }
        scene.addProperty("duration", over + 2 + PATH);
        SceneKeys.put(scene, track, event(over, "jump", "to", "end"));
        SceneKeys.put(scene, track, event(over + 1, "checkpoint", "name", "path_" + way));
        SceneKeys.put(scene, track, event(over + 1 + PATH, "checkpoint", "name", "end"));
        return "path_" + way;
    }

    private static boolean mark(JsonObject key, String name) {
        return key.has("action")
                && key.get("action").getAsString().equals("checkpoint")
                && key.get("name").getAsString().equals(name);
    }

    private static boolean has(JsonObject scene, String name) {
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var e : SceneKeys.keys(scene, t)) if (mark(e.getAsJsonObject(), name)) return true;
        return false;
    }

    private static JsonObject event(int t, String action, String field, String value) {
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.addProperty("action", action);
        k.addProperty(field, value);
        return k;
    }

    // --- what happens near it ---

    /** The part of {@code hover} that moves a hand of the player, or plays an animation. */
    static Optional<JsonObject> lean(JsonObject answer, boolean hand) {
        if (!answer.has("hover")) return Optional.empty();
        for (var e : answer.getAsJsonArray("hover")) {
            JsonObject l = e.getAsJsonObject();
            boolean player = !l.has("who") || l.get("who").getAsString().equals("player");
            if (player && (hand ? l.has("to") || l.has("pos") : l.has("anim"))) return Optional.of(l);
        }
        return Optional.empty();
    }

    private static JsonObject made(JsonObject answer, boolean hand) {
        return lean(answer, hand).orElseGet(() -> {
            JsonObject l = new JsonObject();
            l.addProperty("who", "player");
            if (!answer.has("hover")) answer.add("hover", new JsonArray());
            answer.getAsJsonArray("hover").add(l);
            return l;
        });
    }

    static void drop(JsonObject answer, boolean hand) {
        lean(answer, hand).ifPresent(l -> answer.getAsJsonArray("hover").remove(l));
        if (answer.has("hover") && answer.getAsJsonArray("hover").isEmpty()) answer.remove("hover");
    }

    /** The hand goes to a place, or with {@code thing} to that thing and {@code at} counts from it. */
    static void reach(JsonObject answer, String hand, String thing, V3 at) {
        JsonObject l = made(answer, true);
        for (String old : new String[] {"to", "pos", "offset", "at", "power"}) l.remove(old);
        if (hand.equals("right")) l.remove("hand");
        else l.addProperty("hand", hand);
        if (!thing.isEmpty()) l.addProperty("to", thing);
        l.add(thing.isEmpty() ? "pos" : "offset", SceneKeys.vec(at.x(), at.y(), at.z()));
    }

    static void anim(JsonObject answer, String anim) {
        if (anim.isEmpty()) drop(answer, false);
        else made(answer, false).addProperty("anim", anim);
    }

    static String hand(JsonObject answer) {
        return lean(answer, true)
                .map(l -> l.has("hand") ? l.get("hand").getAsString() : "right")
                .orElse("");
    }
}
