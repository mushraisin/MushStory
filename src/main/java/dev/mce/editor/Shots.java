package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * The keys of the camera seen as pieces of film (D184). A shot begins at the first key, at a cut, or at a key with a
 * name of a shot, which is come to smoothly; it goes on until the next one begins.
 */
final class Shots {
    /** Marks the beginning of a shot that is come to without a cut. */
    static final String PASS = "pass";

    /** How far a camera that begins to move goes, in blocks, and how long a smooth passing takes, in ticks. */
    private static final double PUSH = 1.5;

    static final int PASSING = 20;

    /** @param number from 1 */
    record Shot(int number, List<JsonObject> keys, int from, int till) {
        JsonObject first() {
            return keys.getFirst();
        }

        JsonObject last() {
            return keys.getLast();
        }

        boolean still() {
            return keys.size() == 1;
        }
    }

    private Shots() {}

    /** The track of the camera, or -1. */
    static int track(JsonObject scene) {
        return ShotKeys.track(scene, -1);
    }

    static List<Shot> of(JsonObject scene) {
        int track = track(scene);
        if (track < 0) return List.of();
        JsonArray keys = SceneKeys.keys(scene, track);
        List<List<JsonObject>> pieces = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            JsonObject k = keys.get(i).getAsJsonObject();
            if (i == 0 || begins(k)) pieces.add(new ArrayList<>());
            pieces.getLast().add(k);
        }
        List<Shot> out = new ArrayList<>();
        int end = SceneKeys.duration(scene);
        for (int i = 0; i < pieces.size(); i++) {
            int from = i == 0 ? 0 : time(pieces.get(i).getFirst());
            int till = i + 1 < pieces.size() ? time(pieces.get(i + 1).getFirst()) : Math.max(end, from + 1);
            out.add(new Shot(i + 1, List.copyOf(pieces.get(i)), from, till));
        }
        return out;
    }

    static boolean begins(JsonObject key) {
        return cut(key) || key.has("shot");
    }

    private static boolean cut(JsonObject key) {
        return key.has("cut") && key.get("cut").getAsBoolean();
    }

    static int time(JsonObject key) {
        return SceneKeys.number(key, "t");
    }

    /** The shot at a moment, or null when there is no camera. */
    static Shot at(JsonObject scene, int time) {
        Shot out = null;
        for (Shot s : of(scene)) if (out == null || s.from <= time) out = s;
        return out;
    }

    /** The shot a key is a part of, or null. */
    static Shot with(JsonObject scene, JsonObject key) {
        for (Shot s : of(scene)) for (JsonObject k : s.keys) if (k == key) return s;
        return null;
    }

    // --- changes ---

    /** A new shot begins at a moment with what is seen in {@code now}; its key. */
    static JsonObject begin(JsonObject scene, int time, ShotKeys.View now) {
        int track = track(scene);
        JsonObject key = new JsonObject();
        if (track >= 0) {
            int have = SceneKeys.keyAt(scene, track, time);
            if (have >= 0) key = SceneKeys.key(scene, track, have);
        }
        for (String old : new String[] {"target", "follow", "offset", "perspective", "hold", "ease", "smooth", "shot"})
            key.remove(old);
        key.addProperty("t", time);
        place(key, now);
        if (time > 0 && track >= 0 && !SceneKeys.keys(scene, track).isEmpty()) key.addProperty("cut", true);
        SceneKeys.putCamera(scene, key);
        return key;
    }

    /** The camera stands where {@code v} says and looks as it does. */
    static void place(JsonObject key, ShotKeys.View v) {
        key.add("pos", SceneKeys.vec(v.pos().x(), v.pos().y(), v.pos().z()));
        key.add("rot", SceneKeys.vec(v.pitch(), v.yaw(), v.roll()));
        key.addProperty("fov", Math.round(v.fov() * 10) / 10.0);
    }

    /** Where one shot ends and the next one begins; points inside both keep their share of the time. */
    static void border(JsonObject scene, Shot before, Shot after, int time) {
        int t = Math.clamp(time, before.from + before.keys.size(), after.till - after.keys.size());
        squeeze(scene, before, before.from, t);
        squeeze(scene, after, t, after.till);
    }

    private static void squeeze(JsonObject scene, Shot s, int from, int till) {
        int track = track(scene), was = Math.max(1, s.till - s.from), now = till - from;
        int least = from;
        for (JsonObject k : s.keys) {
            int t = from + (int) Math.round((time(k) - s.from) * (double) now / was);
            t = Math.max(least, t);
            StepNotes.moved(scene, track, k, t);
            k.addProperty("t", t);
            least = t + 1;
        }
    }

    /** How long the picture goes over from the shot before; 0 for a cut, -1 for the first shot. */
    static int passing(JsonObject scene, Shot s) {
        if (s.number == 1) return -1;
        if (cut(s.first())) return 0;
        JsonObject last = of(scene).get(s.number - 2).last();
        return Math.max(1, s.from - time(last) - SceneKeys.number(last, "hold"));
    }

    static void passing(JsonObject scene, Shot s, int ticks) {
        if (s.number == 1) return;
        JsonObject last = of(scene).get(s.number - 2).last(), first = s.first();
        if (ticks <= 0) {
            first.addProperty("cut", true);
            last.remove("hold");
            return;
        }
        first.remove("cut");
        if (!first.has("shot")) first.addProperty("shot", PASS);
        int hold = s.from - time(last) - ticks;
        if (hold > 0) last.addProperty("hold", hold);
        else last.remove("hold");
    }

    /** Only the first point is left. */
    static void still(JsonObject scene, Shot s) {
        drop(scene, s, 1);
        s.first().remove("smooth");
        s.first().remove("hold");
    }

    private static void drop(JsonObject scene, Shot s, int from) {
        JsonArray keys = SceneKeys.keys(scene, track(scene));
        for (int i = keys.size() - 1; i >= 0; i--) {
            JsonObject k = keys.get(i).getAsJsonObject();
            for (int n = from; n < s.keys.size(); n++) if (s.keys.get(n) == k) keys.remove(i);
        }
    }

    /** The camera goes from what is seen a little forward by the end of the shot; the new point. */
    static JsonObject go(JsonObject scene, Shot s, ShotKeys.View now) {
        still(scene, s);
        JsonObject to = s.first().deepCopy();
        for (String only : new String[] {"cut", "shot", "hold"}) to.remove(only);
        to.addProperty("t", Math.max(s.from + 1, s.till - 1));
        if (!to.has("pos") || !to.has("rot") && !to.has("target")) place(to, now);
        ShotKeys.slide(to, now, dev.mce.data.model.V3.ZERO, 0, 0, PUSH);
        SceneKeys.put(scene, track(scene), to);
        return to;
    }

    /**
     * Around somebody, always looking at them.
     *
     * @param middle where they are now, in the space of the scene
     * @param turn degrees; less than 0 the other way round
     */
    static void around(
            JsonObject scene, Shot s, ShotKeys.View now, String who, dev.mce.data.model.V3 middle, double turn) {
        still(scene, s);
        double x = now.pos().x() - middle.x(), z = now.pos().z() - middle.z();
        double far = Math.max(1.2, Math.hypot(x, z)), angle = Math.atan2(z, x);
        int parts = Math.max(2, (int) Math.ceil(Math.abs(turn) / 30)), track = track(scene);
        int end = Math.max(s.from + parts, s.till - 1), begin = time(s.first());
        for (int i = 0; i <= parts; i++) {
            JsonObject k = i == 0 ? s.first() : new JsonObject();
            double a = angle + Math.toRadians(turn) * i / parts;
            k.add(
                    "pos",
                    SceneKeys.vec(
                            middle.x() + Math.cos(a) * far, now.pos().y(), middle.z() + Math.sin(a) * far));
            k.remove("rot");
            k.remove("follow");
            k.remove("offset");
            k.remove("perspective");
            k.addProperty("target", who);
            k.addProperty("fov", Math.round(now.fov() * 10) / 10.0);
            k.addProperty("smooth", true);
            if (i == 0) continue;
            k.addProperty("t", begin + (int) Math.round((end - begin) * (double) i / parts));
            SceneKeys.put(scene, track, k);
        }
    }

    /** The camera goes along with somebody, as far from them as it is now. */
    static void follow(JsonObject scene, Shot s, ShotKeys.View now, String who, dev.mce.data.model.V3 middle) {
        still(scene, s);
        JsonObject k = s.first();
        for (String old : new String[] {"rot", "perspective", "pos"}) k.remove(old);
        k.addProperty("target", who);
        k.addProperty("follow", true);
        k.add(
                "offset",
                SceneKeys.vec(
                        now.pos().x() - middle.x(), now.pos().y() - middle.y(), now.pos().z() - middle.z()));
        k.addProperty("fov", Math.round(now.fov() * 10) / 10.0);
    }

    /** What somebody sees. */
    static void eyes(JsonObject scene, Shot s, String who) {
        still(scene, s);
        JsonObject k = s.first();
        for (String old : new String[] {"rot", "pos", "follow", "offset"}) k.remove(old);
        k.addProperty("target", who);
        k.addProperty("perspective", "first");
    }

    /** Back to a camera that stands by itself. */
    static void free(JsonObject scene, Shot s, ShotKeys.View now) {
        still(scene, s);
        JsonObject k = s.first();
        for (String old : new String[] {"target", "follow", "offset", "perspective"}) k.remove(old);
        place(k, now);
    }

    /** What a shot does. */
    enum Way {
        STILL,
        GO,
        AROUND,
        FOLLOW,
        EYES
    }

    static Way way(Shot s) {
        JsonObject k = s.first();
        boolean target = k.has("target");
        if (target && !k.has("pos") && k.has("perspective")) return Way.EYES;
        if (ShotKeys.follows(k)) return Way.FOLLOW;
        if (s.keys.size() >= 3 && target && s.keys.stream().allMatch(x -> k.get("target").equals(x.get("target"))))
            return Way.AROUND;
        return s.still() ? Way.STILL : Way.GO;
    }
}
