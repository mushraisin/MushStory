package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Changes to the keys of an animation document for the pose editor (D23). Keys stay in time order. */
final class PoseKeys {
    private PoseKeys() {}

    static JsonArray keys(JsonObject anim) {
        if (!anim.has("keys")) anim.add("keys", new JsonArray());
        return anim.getAsJsonArray("keys");
    }

    static JsonObject key(JsonObject anim, int i) {
        return keys(anim).get(i).getAsJsonObject();
    }

    static int time(JsonObject anim, int i) {
        return SceneKeys.number(key(anim, i), "t");
    }

    static int length(JsonObject anim) {
        return Math.max(1, SceneKeys.number(anim, "length"));
    }

    /** Changes the length; keys keep their time, so it is never shorter than the last one. */
    static void length(JsonObject anim, int ticks) {
        int n = keys(anim).size();
        anim.addProperty("length", Math.max(Math.max(1, ticks), n == 0 ? 1 : time(anim, n - 1)));
    }

    /** The key exactly at {@code t}, or -1. */
    static int at(JsonObject anim, int t) {
        for (int i = 0; i < keys(anim).size(); i++) if (time(anim, i) == t) return i;
        return -1;
    }

    /** The key at {@code t}, made if there is none; a new one starts without bones. */
    static JsonObject need(JsonObject anim, int t) {
        int i = at(anim, t);
        if (i >= 0) return key(anim, i);
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        insert(anim, k);
        return k;
    }

    private static void insert(JsonObject anim, JsonObject k) {
        List<JsonElement> all = new ArrayList<>(keys(anim).asList());
        int t = SceneKeys.number(k, "t"), to = 0;
        while (to < all.size() && SceneKeys.number(all.get(to).getAsJsonObject(), "t") < t) to++;
        all.add(to, k);
        JsonArray next = new JsonArray();
        all.forEach(next::add);
        anim.add("keys", next);
        length(anim, length(anim));
    }

    /** Moves a key in time; a time another key already has is refused. */
    static boolean move(JsonObject anim, int i, int t) {
        if (t < 0 || at(anim, t) >= 0) return false;
        JsonObject k = keys(anim).remove(i).getAsJsonObject();
        k.addProperty("t", t);
        insert(anim, k);
        return true;
    }

    /** Removes a key; the last one stays, because an animation needs one. */
    static boolean remove(JsonObject anim, int i) {
        if (i < 0 || keys(anim).size() < 2) return false;
        keys(anim).remove(i);
        return true;
    }

    static void set(JsonObject key, String part, String bone, V3 v) {
        if (!key.has(part)) key.add(part, new JsonObject());
        JsonArray a = new JsonArray();
        for (double x : new double[] {v.x(), v.y(), v.z()}) a.add(number(Math.round(x * 100) / 100.0));
        key.getAsJsonObject(part).add(bone, a);
    }

    /**
     * A bone moved for the first time stays as it was up to the key before this one, or it would be turned
     * from the very start.
     */
    static void anchor(JsonArray keys, int time, String part, String bone) {
        JsonObject before = null;
        for (JsonElement e : keys) {
            JsonObject k = e.getAsJsonObject();
            if (SceneKeys.number(k, "t") >= time) break;
            if (k.has(part) && k.getAsJsonObject(part).has(bone)) return;
            if (!k.has("free")) before = k;
        }
        if (before != null) set(before, part, bone, Part.usual(part));
    }

    /** Where the way into a pose ends; 0: it has none. */
    static int into(JsonObject anim) {
        return anim.has("loop") && anim.get("loop").getAsBoolean() && anim.has("into")
                ? anim.get("into").getAsInt()
                : 0;
    }

    /** What is before this time is the way into the pose; once more at the same place: there is none. */
    static void into(JsonObject anim, int time, int length) {
        if (time == 0 || time == into(anim) || time >= length) {
            anim.remove("into");
            return;
        }
        anim.addProperty("into", time);
        close(anim, time, length);
    }

    /** A round from here to the end has no jump: what has no place of its own at the end is as it is here. */
    private static void close(JsonObject anim, int from, int to) {
        JsonObject here = need(anim, from), end = need(anim, to);
        for (String part : Part.FIELDS) {
            Set<String> bones = new TreeSet<>();
            for (JsonElement e : keys(anim))
                if (e.getAsJsonObject().has(part))
                    bones.addAll(e.getAsJsonObject().getAsJsonObject(part).keySet());
            for (String b : bones) {
                V3 v = between(anim, part, b, from);
                if (value(here, part, b) == null) set(here, part, b, v);
                if (value(end, part, b) == null) set(end, part, b, v);
            }
        }
    }

    private static V3 value(JsonObject key, String part, String bone) {
        if (!key.has(part) || !key.getAsJsonObject(part).has(bone)) return null;
        JsonArray a = key.getAsJsonObject(part).getAsJsonArray(bone);
        return new V3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private static V3 between(JsonObject anim, String part, String bone, int t) {
        V3 a = null, b = null;
        int ta = 0, tb = 0;
        for (JsonElement e : keys(anim)) {
            JsonObject k = e.getAsJsonObject();
            V3 v = value(k, part, bone);
            if (v == null) continue;
            int at = SceneKeys.number(k, "t");
            if (at <= t) {
                a = v;
                ta = at;
            } else {
                b = v;
                tb = at;
                break;
            }
        }
        if (a == null || b == null) return a == null ? b : a;
        double u = (t - ta) / (double) (tb - ta);
        return new V3(a.x() + (b.x() - a.x()) * u, a.y() + (b.y() - a.y()) * u, a.z() + (b.z() - a.z()) * u);
    }

    static boolean has(JsonObject key, String bone) {
        for (String part : Part.FIELDS)
            if (key.has(part) && key.getAsJsonObject(part).has(bone)) return true;
        return false;
    }

    /** Swaps left and right in one key: the same pose seen in a mirror. */
    static void mirror(JsonObject key) {
        for (String part : Part.FIELDS) {
            if (!key.has(part)) continue;
            boolean face = part.equals("face");
            JsonObject next = new JsonObject();
            for (var e : key.getAsJsonObject(part).entrySet()) {
                String name = e.getKey();
                if (name.startsWith("left_")) name = "right_" + name.substring(5);
                else if (name.startsWith("right_")) name = "left_" + name.substring(6);
                JsonArray a = e.getValue().getAsJsonArray(), b = new JsonArray();
                for (int i = 0; i < 3; i++) {
                    double v = a.get(i).getAsDouble();
                    if (face && !name.equals("look")) {
                        boolean pair = !name.equals("mouth") && i < 2; // lids and brows change places
                        b.add(a.get(pair ? 1 - i : i));
                        continue;
                    }
                    boolean flips = switch (part) {
                        case "rot" -> i > 0; // turns change sign except the nod
                        case "facePos" -> i != 1; // sideways, and the turn in the picture
                        case "faceSize" -> false;
                        default -> i == 0; // places only sideways
                    };
                    b.add(number(flips ? -v : v));
                }
                next.add(name, b);
            }
            key.add(part, next);
        }
    }

    /** Whole numbers without a decimal point and without "-0". */
    private static JsonPrimitive number(double v) {
        return v == Math.rint(v) ? new JsonPrimitive((int) v) : new JsonPrimitive(v);
    }
}
