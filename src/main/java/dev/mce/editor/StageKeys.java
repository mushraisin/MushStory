package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.Optional;

/** Changes to the pose tracks of a scene document (D43): poses set in the scene itself. */
final class StageKeys {
    private static final String TYPE = "pose";

    private StageKeys() {}

    /** The pose track of somebody, or -1. */
    static int track(JsonObject scene, String who) {
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i);
            boolean muted = t.has("muted") && t.get("muted").getAsBoolean();
            boolean pose = TYPE.equals(t.get("type").getAsString()) && t.has("target");
            if (!muted && pose && who.equals(t.get("target").getAsString())) return i;
        }
        return -1;
    }

    /** Whom the picked track is about, if it is a body. */
    static Optional<String> body(JsonObject scene, int track) {
        if (track < 0 || track >= SceneKeys.tracks(scene).size()) return Optional.empty();
        JsonObject t = SceneKeys.track(scene, track);
        boolean body = List.of("actor", "anim", "pose").contains(t.get("type").getAsString());
        return body && t.has("target") ? Optional.of(t.get("target").getAsString()) : Optional.empty();
    }

    /** Makes the track, with a first key from which the body will start to move. Returns the track. */
    static int open(JsonObject scene, String who, int time) {
        JsonObject t = new JsonObject(), k = new JsonObject();
        t.addProperty("type", TYPE);
        t.addProperty("target", who);
        k.addProperty("t", time);
        k.addProperty("free", true);
        JsonArray keys = new JsonArray();
        keys.add(k);
        t.add("keys", keys);
        SceneKeys.tracks(scene).add(t);
        return SceneKeys.tracks(scene).size() - 1;
    }

    /** The key at a moment, made if there is none; a pose is about to be written into it. */
    static JsonObject need(JsonObject scene, int track, int time) {
        int at = SceneKeys.keyAt(scene, track, time);
        if (at < 0) {
            JsonObject k = new JsonObject();
            k.addProperty("t", time);
            at = SceneKeys.put(scene, track, k);
        }
        JsonObject key = SceneKeys.key(scene, track, at);
        key.remove("free");
        return key;
    }

    /** Writes a bone at a moment. */
    static void set(JsonObject scene, int track, int time, String part, String bone, V3 to) {
        PoseKeys.set(need(scene, track, time), part, bone, to);
        PoseKeys.anchor(SceneKeys.keys(scene, track), time, part, bone);
    }

    /** From this moment on the body is on its own. */
    static void free(JsonObject scene, int track, int time) {
        JsonObject k = need(scene, track, time);
        for (String part : Part.FIELDS) k.remove(part);
        k.addProperty("free", true);
    }
}
