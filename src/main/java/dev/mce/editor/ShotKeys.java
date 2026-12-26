package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;

/** Changes to camera keys, for a camera led by the mouse (D38). All in the space of the scene. */
final class ShotKeys {
    /** Where the camera is and looks at a moment. */
    record View(V3 pos, double pitch, double yaw, double roll, double fov) {}

    private ShotKeys() {}

    /** The camera track to work on: one with a key right here, else the first that is not off; or -1. */
    static int track(JsonObject scene, int time) {
        int first = -1;
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i);
            boolean off = t.has("muted") && t.get("muted").getAsBoolean();
            if (off || !"camera".equals(t.get("type").getAsString())) continue;
            if (SceneKeys.keyAt(scene, i, time) >= 0) return i;
            if (first < 0 && !SceneKeys.keys(scene, i).isEmpty()) first = i;
        }
        return first;
    }

    /** The key at a moment; made from the one before, with what is seen there, when there is none. */
    static int at(JsonObject scene, int track, int time, View now) {
        int have = SceneKeys.keyAt(scene, track, time);
        if (have >= 0) return have;
        JsonArray keys = SceneKeys.keys(scene, track);
        JsonObject like = keys.get(0).getAsJsonObject();
        for (JsonElement e : keys) {
            if (SceneKeys.number(e.getAsJsonObject(), "t") <= time) like = e.getAsJsonObject();
        }
        JsonObject key = like.deepCopy();
        for (String only : new String[] {"cut", "hold", "shot"}) key.remove(only); // of that moment alone
        key.addProperty("t", time);
        if (!follows(key)) key.add("pos", vec(now.pos));
        if (key.has("rot") || !key.has("target")) key.add("rot", SceneKeys.vec(now.pitch, now.yaw, now.roll));
        key.addProperty("fov", round(now.fov));
        return SceneKeys.put(scene, track, key);
    }

    /** The camera goes along with its target, and its place is counted from there. */
    static boolean follows(JsonObject key) {
        return key.has("target")
                && (!key.has("pos") || key.has("follow") && key.get("follow").getAsBoolean());
    }

    /** Aims by hand; a shot that looked at something stops looking there, unless it follows it. */
    static void turn(JsonObject key, View from, double pitch, double yaw) {
        if (!follows(key)) {
            key.add("pos", vec(from.pos));
            key.remove("target");
            key.remove("offset");
        }
        double up = Math.max(-90, Math.min(90, from.pitch + pitch));
        key.add("rot", SceneKeys.vec(up, from.yaw + yaw, from.roll));
    }

    /** Moves the camera to its right, up and forward; a target stays in the middle. */
    static void slide(JsonObject key, View from, V3 offset, double right, double up, double forward) {
        double p = Math.toRadians(from.pitch), y = Math.toRadians(from.yaw);
        double cp = Math.cos(p), sp = Math.sin(p), cy = Math.cos(y), sy = Math.sin(y);
        V3 by = new V3(
                forward * cp * cy - right * sy + up * sp * cy,
                up * cp - forward * sp,
                forward * cp * sy + right * cy + up * sp * sy);
        if (follows(key)) {
            key.add("offset", vec(plus(offset, by)));
            return;
        }
        key.add("pos", vec(plus(from.pos, by)));
        if (!key.has("rot") && !key.has("target")) key.add("rot", SceneKeys.vec(from.pitch, from.yaw, from.roll));
    }

    static void zoom(JsonObject key, double fov) {
        key.addProperty("fov", round(Math.max(10, Math.min(140, fov))));
    }

    private static V3 plus(V3 a, V3 b) {
        return new V3(a.x() + b.x(), a.y() + b.y(), a.z() + b.z());
    }

    private static JsonArray vec(V3 v) {
        return SceneKeys.vec(v.x(), v.y(), v.z());
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
