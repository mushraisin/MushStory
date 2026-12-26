package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;

/** Changes to the tracks and keys of a scene document for the time scale (D21). Keys stay in time order. */
final class SceneKeys {
    private SceneKeys() {}

    static JsonArray tracks(JsonObject scene) {
        if (!scene.has("tracks")) scene.add("tracks", new JsonArray());
        return scene.getAsJsonArray("tracks");
    }

    static JsonObject track(JsonObject scene, int track) {
        return tracks(scene).get(track).getAsJsonObject();
    }

    static JsonArray keys(JsonObject scene, int track) {
        JsonObject t = track(scene, track);
        if (!t.has("keys")) t.add("keys", new JsonArray());
        return t.getAsJsonArray("keys");
    }

    static JsonObject key(JsonObject scene, int track, int key) {
        return keys(scene, track).get(key).getAsJsonObject();
    }

    static int number(JsonObject o, String field) {
        return o.has(field)
                        && o.get(field).isJsonPrimitive()
                        && o.getAsJsonPrimitive(field).isNumber()
                ? o.get(field).getAsInt()
                : 0;
    }

    static int duration(JsonObject scene) {
        return Math.max(1, number(scene, "duration"));
    }

    static String path(int track, int key) {
        return "tracks[" + track + "].keys[" + key + "]";
    }

    /** A moment when a key shows best what it does; an animation goes on, {@code tried} ticks by now. */
    static int seen(JsonObject key, int tried) {
        int t = number(key, "t");
        if (key.has("anim")) return t + tried % 60;
        return t + Math.min(key.has("blend") ? number(key, "blend") : 10, number(key, "ticks") / 2);
    }

    /** How long a key stays visible: a subtitle, an effect, a fade, a camera hold. */
    static int length(JsonObject key) {
        if (SoundWaves.sound(key)) return 0; // music may be longer than the scene, which cuts it off
        return number(key, "ticks") + number(key, "in") + number(key, "hold") + number(key, "out");
    }

    /** When the last key is over. */
    static int end(JsonObject scene) {
        int end = 1;
        for (int t = 0; t < tracks(scene).size(); t++) {
            for (var k : keys(scene, t)) {
                JsonObject key = k.getAsJsonObject();
                end = Math.max(end, number(key, "t") + length(key));
            }
        }
        return end;
    }

    /** Sets the length of the scene, never shorter than its keys. */
    static void duration(JsonObject scene, int ticks) {
        scene.addProperty("duration", Math.max(ticks, end(scene)));
    }

    /** Puts a key at its place in time, after keys with the same time; returns where it went. */
    static int put(JsonObject scene, int track, JsonObject key) {
        JsonArray keys = keys(scene, track);
        int at = 0;
        while (at < keys.size() && number(keys.get(at).getAsJsonObject(), "t") <= number(key, "t")) at++;
        keys.add(key);
        for (int i = keys.size() - 1; i > at; i--) keys.set(i, keys.get(i - 1));
        keys.set(at, key);
        duration(scene, duration(scene));
        return at;
    }

    /** Moves a key in time; returns its new place in the track. */
    static int move(JsonObject scene, int track, int key, int t) {
        JsonObject k = keys(scene, track).remove(key).getAsJsonObject();
        StepNotes.moved(scene, track, k, Math.max(0, t));
        k.addProperty("t", Math.max(0, t));
        return put(scene, track, k);
    }

    /** Removes a key, and the track with its last key. */
    static void remove(JsonObject scene, int track, int key) {
        keys(scene, track).remove(key);
        if (keys(scene, track).isEmpty()) tracks(scene).remove(track);
    }

    /** The first track of a type, or -1. */
    static int find(JsonObject scene, String type) {
        for (int i = 0; i < tracks(scene).size(); i++) {
            if (type.equals(track(scene, i).get("type").getAsString())) return i;
        }
        return -1;
    }

    /**
     * Puts a camera key, making the track if there is none. The same moment twice means a better
     * shot, not two keys. Returns the track and the key.
     */
    static int[] putCamera(JsonObject scene, JsonObject key) {
        int track = find(scene, "camera");
        if (track < 0) {
            JsonObject t = new JsonObject();
            t.addProperty("type", "camera");
            tracks(scene).add(t);
            track = tracks(scene).size() - 1;
        }
        JsonArray keys = keys(scene, track);
        for (int i = keys.size() - 1; i >= 0; i--) {
            if (number(keys.get(i).getAsJsonObject(), "t") == number(key, "t")) keys.remove(i);
        }
        return new int[] {track, put(scene, track, key)};
    }

    /** A camera key that shows what a player sees, in the space of the scene. */
    static JsonObject camera(int t, AnchorFrame frame, V3 eye, float pitch, float yaw) {
        V3 local = frame.toLocal(eye);
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.add("pos", vec(local.x(), local.y(), local.z()));
        k.add("rot", vec(pitch, net.minecraft.util.Mth.wrapDegrees(yaw - frame.yaw()), 0));
        return k;
    }

    /** The key right at a moment, or -1. */
    static int keyAt(JsonObject scene, int track, int time) {
        JsonArray keys = track < 0 ? new JsonArray() : keys(scene, track);
        for (int i = 0; i < keys.size(); i++) {
            if (number(keys.get(i).getAsJsonObject(), "t") == time) return i;
        }
        return -1;
    }

    /** Adds a key, or with track -1 a whole new track with its first key; returns the track and the key. */
    static int[] add(JsonObject scene, int track, JsonObject made, int time) {
        if (track < 0) {
            track = tracks(scene).size();
            tracks(scene).add(made);
            made = keys(scene, track).remove(0).getAsJsonObject();
        }
        made.addProperty("t", time);
        return new int[] {track, put(scene, track, made)};
    }

    /** A key, or null when there is none like that. */
    static JsonObject find(JsonObject scene, int track, int key) {
        if (track < 0 || track >= tracks(scene).size()) return null;
        return key >= 0 && key < keys(scene, track).size() ? key(scene, track, key) : null;
    }

    static JsonArray vec(double... v) {
        JsonArray a = new JsonArray();
        for (double d : v) a.add(Math.round(d * 100) / 100.0 + 0.0); // + 0.0 turns -0.0 into 0.0
        return a;
    }
}
