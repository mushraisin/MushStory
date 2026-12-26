package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Animations of a Blockbench project (D59). Curves are written as many short straight pieces, so every way
 * of Blockbench to go from key to key looks the same in the game.
 */
final class BbMoves {
    private static final double STEP = 0.05, JUMP = 0.001;

    /** One key: when, its value before and after that moment, and how it goes on. */
    private record Key(double t, String[] pre, String[] post, String way, JsonObject raw) {
        boolean plain() {
            return numeric(pre) && numeric(post);
        }

        double value(int axis) {
            return Double.parseDouble(post[axis]);
        }

        double before(int axis) {
            return Double.parseDouble(pre[axis]);
        }
    }

    private final boolean old;
    private final Map<String, String> bones;

    /** @param old before Blockbench 5 keys were saved with the signs of the game */
    BbMoves(boolean old, Map<String, String> bones) {
        this.old = old;
        this.bones = bones;
    }

    JsonObject read(JsonArray animations) {
        JsonObject all = new JsonObject();
        for (JsonElement e : animations) {
            JsonObject a = e.getAsJsonObject();
            all.add(BbModel.free(all, BbModel.move(BbModel.text(a, "name", "move"))), animation(a));
        }
        JsonObject out = new JsonObject();
        out.addProperty("format_version", "1.8.0");
        out.add("animations", all);
        return out;
    }

    private JsonObject animation(JsonObject a) {
        JsonObject out = new JsonObject();
        String loop = BbModel.text(a, "loop", "once");
        if (loop.equals("loop") || loop.equals("true")) out.addProperty("loop", true);
        if (loop.equals("hold")) out.addProperty("loop", "hold_on_last_frame");
        JsonObject moved = new JsonObject();
        JsonObject animators = BbModel.object(a, a.has("animators") ? "animators" : "bones");
        double last = 0;
        for (String id : animators.keySet()) {
            JsonObject animator = animators.getAsJsonObject(id);
            if (!BbModel.text(animator, "type", "bone").equals("bone")) continue;
            String bone = bones.getOrDefault(id, BbModel.text(animator, "name", ""));
            if (!bones.containsValue(bone)) continue;
            JsonObject channels = new JsonObject();
            for (String channel : new String[] {"rotation", "position", "scale"}) {
                List<Key> keys = keys(BbModel.list(animator, "keyframes"), channel);
                if (keys.isEmpty()) continue;
                last = Math.max(last, keys.get(keys.size() - 1).t());
                channels.add(channel, track(keys));
            }
            if (channels.size() > 0) moved.add(bone, channels);
        }
        double length = Math.max(BbModel.number(a, "length", 0), last);
        out.addProperty("animation_length", length > 0 ? length : STEP);
        out.add("bones", moved);
        return out;
    }

    private List<Key> keys(JsonArray raw, String channel) {
        List<Key> out = new ArrayList<>();
        for (JsonElement e : raw) {
            JsonObject k = e.getAsJsonObject();
            JsonArray points = BbModel.list(k, "data_points");
            if (!BbModel.text(k, "channel", "").equals(channel) || points.isEmpty()) continue;
            String[] pre = point(points.get(0).getAsJsonObject(), channel);
            String[] post = point(points.get(points.size() - 1).getAsJsonObject(), channel);
            out.add(new Key(time(k), pre, post, BbModel.text(k, "interpolation", "linear"), k));
        }
        out.sort(Comparator.comparingDouble(Key::t));
        return out;
    }

    private static double time(JsonObject k) {
        return Double.parseDouble(BbModel.text(k, "time", "0"));
    }

    private String[] point(JsonObject p, String channel) {
        String none = channel.equals("scale") ? "1" : "0";
        String[] out = new String[3];
        for (int i = 0; i < 3; i++) {
            String v = BbModel.text(p, "xyz".substring(i, i + 1), none).strip();
            if (v.isEmpty()) v = none;
            out[i] = flips(channel, i) ? minus(v) : v;
        }
        return out;
    }

    private boolean flips(String channel, int axis) {
        return !old && (axis == 0 && !channel.equals("scale") || axis == 1 && channel.equals("rotation"));
    }

    private static String minus(String v) {
        return number(v) ? String.valueOf(-Double.parseDouble(v)) : "-(" + v + ")";
    }

    private static boolean number(String v) {
        return v.matches("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");
    }

    private static boolean numeric(String[] v) {
        return number(v[0]) && number(v[1]) && number(v[2]);
    }

    // --- from key to key ---

    private JsonObject track(List<Key> keys) {
        TreeMap<Double, JsonObject> out = new TreeMap<>();
        for (int i = 0; i < keys.size(); i++) {
            Key k = keys.get(i);
            Key from = i > 0 ? keys.get(i - 1) : null;
            if (from != null) between(keys, i - 1, out);
            boolean step = from != null && from.way().equals("step");
            String[] arrives = step ? from.post() : k.pre();
            if (from != null && k.t() - from.t() > JUMP * 2 && !java.util.Arrays.equals(arrives, k.post()))
                out.put(k.t() - JUMP, vector(arrives));
            JsonObject v = vector(k.post());
            for (String own : new String[] {"easing", "easingArgs"}) // of the GeckoLib plugin
            if (!step && k.raw().has(own) && !k.raw().get(own).isJsonNull())
                    v.add(own, k.raw().get(own));
            out.put(k.t(), v);
        }
        JsonObject o = new JsonObject();
        out.forEach((t, v) -> o.add(String.valueOf(Math.round(t * 1e4) / 1e4), v));
        return o;
    }

    private void between(List<Key> keys, int i, Map<Double, JsonObject> out) {
        Key a = keys.get(i), b = keys.get(i + 1);
        boolean bezier = a.way().equals("bezier") || b.way().equals("bezier");
        boolean smooth = a.way().equals("catmullrom") || b.way().equals("catmullrom");
        if (a.way().equals("step") || !bezier && !smooth || !a.plain() || !b.plain()) return;
        Key before = i > 0 && keys.get(i - 1).plain() ? keys.get(i - 1) : a;
        Key after = i + 2 < keys.size() && keys.get(i + 2).plain() ? keys.get(i + 2) : b;
        int pieces = (int) Math.ceil((b.t() - a.t()) / STEP);
        for (int n = 1; n < pieces; n++) {
            double part = (double) n / pieces;
            String[] v = new String[3];
            for (int x = 0; x < 3; x++) {
                double at = bezier
                        ? bezier(a, b, x, part)
                        : curve(before.value(x), a.value(x), b.before(x), after.before(x), part);
                v[x] = String.valueOf(Math.round(at * 1e4) / 1e4);
            }
            out.put(a.t() + (b.t() - a.t()) * part, vector(v));
        }
    }

    /** Through all four values, as the curves of Blockbench go. */
    static double curve(double p0, double p1, double p2, double p3, double t) {
        double v0 = (p2 - p0) / 2, v1 = (p3 - p1) / 2;
        return (2 * p1 - 2 * p2 + v0 + v1) * t * t * t + (-3 * p1 + 3 * p2 - 2 * v0 - v1) * t * t + v0 * t + p1;
    }

    private double bezier(Key a, Key b, int axis, double part) {
        double length = b.t() - a.t(), want = length * part;
        double t1 = Math.clamp(handle(a, "bezier_right_time", axis, 0.1), 0, length);
        double t2 = length + Math.clamp(handle(b, "bezier_left_time", axis, -0.1), -length, 0);
        String channel = BbModel.text(a.raw(), "channel", "");
        int sign = flips(channel, axis) ? -1 : 1;
        double v0 = a.value(axis), v3 = b.before(axis);
        double v1 = v0 + sign * handle(a, "bezier_right_value", axis, 0);
        double v2 = v3 + sign * handle(b, "bezier_left_value", axis, 0);
        double lo = 0, hi = 1;
        for (int i = 0; i < 30; i++) {
            double mid = (lo + hi) / 2;
            if (cubic(0, t1, t2, length, mid) < want) lo = mid;
            else hi = mid;
        }
        return cubic(v0, v1, v2, v3, (lo + hi) / 2);
    }

    private static double handle(Key k, String name, int axis, double other) {
        JsonArray a = BbModel.list(k.raw(), name);
        return a.size() > axis ? a.get(axis).getAsDouble() : other;
    }

    private static double cubic(double a, double b, double c, double d, double t) {
        double u = 1 - t;
        return u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d;
    }

    private static JsonObject vector(String[] v) {
        JsonArray a = new JsonArray();
        for (String s : v) a.add(number(s) ? new JsonPrimitive(Double.parseDouble(s)) : new JsonPrimitive(s));
        JsonObject o = new JsonObject();
        o.add("vector", a);
        return o;
    }
}
