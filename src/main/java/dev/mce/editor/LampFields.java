package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The light of a thing beside its key on the time line (D76). How bright and of what colour it is belongs to the
 * key, so it changes in time; the rest belongs to the lamp itself.
 */
final class LampFields {
    /** What is not written is so; the order is that of the panel. */
    private static final Map<String, JsonPrimitive> USUAL = new LinkedHashMap<>();

    private static final Map<String, double[]> LIMITS = Map.of(
            "power", new double[] {0, 10},
            "range", new double[] {1, 48},
            "cone", new double[] {0, 170},
            "edge", new double[] {0, 1},
            "haze", new double[] {0, 4},
            "flicker", new double[] {0, 1});

    static {
        USUAL.put("power", new JsonPrimitive(1.0));
        USUAL.put("color", new JsonPrimitive("#ffd9a0"));
        USUAL.put("range", new JsonPrimitive(8.0));
        USUAL.put("cone", new JsonPrimitive(0.0));
        USUAL.put("edge", new JsonPrimitive(0.35));
        USUAL.put("haze", new JsonPrimitive(1.0));
        USUAL.put("flicker", new JsonPrimitive(0.0));
        USUAL.put("shadow", new JsonPrimitive(true));
    }

    private LampFields() {}

    static boolean timed(String name) {
        return name.equals("power") || name.equals("color");
    }

    static Iterable<String> names() {
        return USUAL.keySet();
    }

    /** The light of the thing whose key is at {@code path}; null when it has none. */
    static JsonObject of(DocTree tree, String path) {
        JsonObject track = track(tree, path);
        if (track == null || !track.has("target") || !tree.doc.has("props")) return null;
        for (JsonElement e : tree.doc.getAsJsonArray("props")) {
            JsonObject p = e.getAsJsonObject();
            if (p.has("id") && p.get("id").equals(track.get("target")) && p.has("light"))
                return p.getAsJsonObject("light");
        }
        return null;
    }

    private static JsonObject track(DocTree tree, String path) {
        if (!tree.kind.equals("scene") || !path.matches("tracks\\[\\d+]\\.keys\\[\\d+]")) return null;
        int i = Integer.parseInt(path.substring(7, path.indexOf(']')));
        JsonArray all = SceneKeys.tracks(tree.doc);
        return i < all.size() ? all.get(i).getAsJsonObject() : null;
    }

    /** As it is at this key: written here, at an earlier key, in the lamp, or as usual. */
    static JsonElement now(DocTree tree, String path, JsonObject lamp, String name) {
        JsonElement v = lamp.has(name) ? lamp.get(name) : USUAL.get(name);
        if (!timed(name)) return v;
        int until = Integer.parseInt(path.substring(path.lastIndexOf('[') + 1, path.length() - 1));
        List<JsonElement> keys = track(tree, path).getAsJsonArray("keys").asList();
        for (JsonElement k : keys.subList(0, Math.min(until + 1, keys.size())))
            if (k.getAsJsonObject().has(name)) v = k.getAsJsonObject().get(name);
        return v;
    }

    static double limit(String name, double v) {
        double[] l = LIMITS.get(name);
        return l == null ? v : Math.clamp(v, l[0], l[1]);
    }

    /** A cone narrower than this is a light to all sides. */
    static boolean gone(String name, double v) {
        return name.equals("cone") && v < 5;
    }
}
