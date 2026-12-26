package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.runtime.timeline.Heavens;
import java.util.ArrayList;
import java.util.List;

/** Keys of the sky and of the lands in it (D186). */
final class HeavenKeys {
    private HeavenKeys() {}

    /** The track of the sky, or of the land with this name; -1 for none. */
    static int track(JsonObject scene, String type, String who) {
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++) {
            JsonObject track = SceneKeys.track(scene, t);
            if (track.get("type").getAsString().equals(type) && SceneClip.target(track).equals(who)) return t;
        }
        return -1;
    }

    static int planet(JsonObject scene, String who) {
        return who.isEmpty() ? -1 : track(scene, "planet", who);
    }

    static List<String> planets(JsonObject scene) {
        List<String> out = new ArrayList<>();
        for (var e : SceneKeys.tracks(scene)) {
            JsonObject track = e.getAsJsonObject();
            if (track.get("type").getAsString().equals("planet") && !CutRows.muted(track)) out.add(SceneClip.target(track));
        }
        return out;
    }

    /** The key that says how it is at a moment. */
    static JsonObject now(JsonObject scene, int track, int time) {
        JsonObject out = null;
        for (var e : SceneKeys.keys(scene, track))
            if (out == null || Shots.time(e.getAsJsonObject()) <= time) out = e.getAsJsonObject();
        return out;
    }

    /** What a change is meant for: the only key there is, the one at this moment, or none. */
    static JsonObject meant(JsonObject scene, int track, int time) {
        JsonObject now = now(scene, track, time);
        return SceneKeys.keys(scene, track).size() == 1 || Shots.time(now) == time ? now : null;
    }

    /** One more key of the sky, the same as the one before it. */
    static JsonObject sky(JsonObject scene, int track, int time) {
        JsonObject key = now(scene, track, time).deepCopy();
        return put(scene, track, key, time);
    }

    /** One more key of a land, so that nothing changes yet. */
    static JsonObject land(JsonObject scene, int track, int time, Heavens.Ball b) {
        JsonObject key = now(scene, track, time).deepCopy();
        for (String s : new String[] {"land", "size", "hidden"}) key.remove(s); // they stay as they are by themselves
        KeyCard.put(key, "near", Heavens.near(b.gap(), b.size()), 0.3);
        KeyCard.put(key, "turn", b.turn(), 0);
        KeyCard.put(key, "up", b.up(), 30);
        KeyCard.put(key, "spin", b.spin(), 0);
        KeyCard.put(key, "tilt", b.tilt(), 0);
        KeyCard.put(key, "sun", b.sun(), 60);
        KeyCard.put(key, "crack", b.crack(), 0);
        KeyCard.put(key, "mist", b.mist(), 0.3);
        KeyCard.put(key, "tone", b.tone(), 0.75);
        KeyCard.put(key, "lights", b.lights(), 1);
        return put(scene, track, key, time);
    }

    private static JsonObject put(JsonObject scene, int track, JsonObject key, int time) {
        JsonArray keys = SceneKeys.keys(scene, track);
        key.addProperty("t", time);
        int at = 0;
        while (at < keys.size() && Shots.time(keys.get(at).getAsJsonObject()) <= time) at++;
        keys.add(key);
        for (int i = keys.size() - 1; i > at; i--) keys.set(i, keys.get(i - 1));
        keys.set(at, key);
        return key;
    }
}
