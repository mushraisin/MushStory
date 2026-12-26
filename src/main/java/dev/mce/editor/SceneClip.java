package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** A copied key and the kind of track it came from (D38); it also goes to other scenes. */
record SceneClip(JsonObject track, JsonObject key) {
    /** Whom or what a track is about, or an empty word. */
    static String target(JsonObject track) {
        return track.has("target") ? track.get("target").getAsString() : "";
    }

    static String text(JsonObject o, String field) {
        return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : "";
    }

    /** Something a character does, that another one may do too. */
    boolean body() {
        return track.get("type").getAsString().matches("actor|anim|pose");
    }

    SceneClip onto(String who) {
        JsonObject t = track.deepCopy();
        t.addProperty("target", who);
        return new SceneClip(t, key);
    }

    /** Null when no key is picked. */
    static SceneClip copy(JsonObject scene, int track, int key) {
        JsonObject k = SceneKeys.find(scene, track, key);
        if (k == null) return null;
        JsonObject t = new JsonObject();
        for (String head : new String[] {"type", "target"}) {
            if (SceneKeys.track(scene, track).has(head))
                t.add(head, SceneKeys.track(scene, track).get(head));
        }
        return new SceneClip(t, k.deepCopy());
    }

    /**
     * Puts the copy at a moment: into the picked track when it is of the same type, else into its own
     * one, else into a new one. Returns the track and the key.
     */
    int[] paste(JsonObject scene, int picked, int time) {
        int to = picked >= 0 && picked < SceneKeys.tracks(scene).size() && same(scene, picked, "type") ? picked : -1;
        for (int i = 0; to < 0 && i < SceneKeys.tracks(scene).size(); i++) {
            if (same(scene, i, "type") && same(scene, i, "target")) to = i;
        }
        JsonObject made = key.deepCopy();
        if (to < 0) {
            JsonObject t = track.deepCopy();
            JsonArray keys = new JsonArray();
            keys.add(made);
            t.add("keys", keys);
            return SceneKeys.add(scene, -1, t, time);
        }
        String type = track.get("type").getAsString();
        int there = SceneKeys.keyAt(scene, to, time);
        // one body, thing or camera has one state at a moment; sounds and effects may pile up
        if (there >= 0 && (type.equals("camera") || type.equals("actor") || type.equals("prop")))
            SceneKeys.keys(scene, to).remove(there);
        return SceneKeys.add(scene, to, made, time);
    }

    private boolean same(JsonObject scene, int i, String field) {
        JsonObject t = SceneKeys.track(scene, i);
        return t.has(field) ? t.get(field).equals(track.get(field)) : !track.has(field);
    }

    /** Whom or what a key of this track is about, "" for nobody. */
    static String whose(JsonObject doc, int t, JsonObject k) {
        if (t < 0 || t >= SceneKeys.tracks(doc).size()) return "";
        String who = target(SceneKeys.track(doc, t));
        return who.isEmpty() && k != null ? text(k, "actor") : who;
    }
}
