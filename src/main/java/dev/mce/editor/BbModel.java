package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns a Blockbench project into the geometry and animations GeckoLib reads (D59). Blockbench looks at a
 * model from the other side than the game: X of places and X and Y of turns change their sign.
 */
final class BbModel {
    /** A picture of the project and where its corner is in the common one, in units of the model's UV. */
    record Sheet(byte[] png, double width, double height, double top) {}

    /** @param left parts that are no cubes and were left out */
    record Made(JsonObject geo, JsonObject moves, List<Sheet> sheets, double width, double height, int left) {}

    private final JsonObject project;
    private final boolean block, old;
    private final Map<String, JsonObject> elements = new HashMap<>(), groups = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();
    private final Set<String> taken = new HashSet<>();
    private final JsonArray bones = new JsonArray();
    private final Map<Integer, Sheet> sheets = new LinkedHashMap<>();
    private double width, height;
    private int left;

    private BbModel(JsonObject project) {
        this.project = project;
        JsonObject meta = object(project, "meta");
        block = text(meta, "model_format", "").equals("java_block");
        old = major(text(meta, "format_version", "4")) < 5;
    }

    /** The message of the exception is a translation key. */
    static Made read(JsonObject project) throws IOException {
        try {
            return new BbModel(project).make();
        } catch (RuntimeException e) {
            throw new IOException("mce.editor.model.bad", e);
        }
    }

    private Made make() throws IOException {
        for (JsonElement e : list(project, "elements"))
            elements.put(text(e.getAsJsonObject(), "uuid", ""), e.getAsJsonObject());
        for (JsonElement e : list(project, "groups"))
            groups.put(text(e.getAsJsonObject(), "uuid", ""), e.getAsJsonObject());
        sheets();
        JsonArray loose = new JsonArray();
        for (JsonElement e : list(project, "outliner")) {
            if (e.isJsonObject()) bone(e.getAsJsonObject(), null);
            else loose.add(e);
        }
        if (!loose.isEmpty()) {
            JsonObject rest = new JsonObject();
            rest.addProperty("name", "bb_main");
            rest.add("children", loose);
            bone(rest, null);
        }
        boolean any = false;
        for (JsonElement b : bones) any |= b.getAsJsonObject().has("cubes");
        if (!any) throw new IOException("mce.editor.model.empty");
        JsonObject about = new JsonObject();
        about.addProperty("identifier", "geometry.model");
        about.addProperty("texture_width", width);
        about.addProperty("texture_height", height);
        JsonObject one = new JsonObject();
        one.add("description", about);
        one.add("bones", bones);
        JsonArray all = new JsonArray();
        all.add(one);
        JsonObject geo = new JsonObject();
        geo.addProperty("format_version", "1.12.0");
        geo.add("minecraft:geometry", all);
        JsonObject moves = new BbMoves(old, names).read(list(project, "animations"));
        return new Made(geo, moves, List.copyOf(sheets.values()), width, height, left);
    }

    // --- pictures: a model of the game has one, so several are put under each other ---

    private void sheets() throws IOException {
        JsonObject size = object(project, "resolution");
        JsonArray textures = list(project, "textures");
        Set<Integer> used = new java.util.TreeSet<>();
        for (JsonObject e : elements.values()) {
            JsonObject faces = object(e, "faces");
            for (String side : faces.keySet()) {
                int t = texture(faces.getAsJsonObject(side));
                if (t >= 0 && t < textures.size()) used.add(t);
            }
        }
        if (used.isEmpty() && !textures.isEmpty()) used.add(0);
        if (used.isEmpty()) throw new IOException("mce.editor.model.no_texture");
        for (int i : used) {
            JsonObject t = textures.get(i).getAsJsonObject();
            String source = text(t, "source", "");
            if (!source.startsWith("data:")) throw new IOException("mce.editor.model.no_texture");
            byte[] png = Base64.getDecoder().decode(source.substring(source.indexOf(',') + 1));
            double w = positive(t, "uv_width", number(size, "width", 16));
            double h = positive(t, "uv_height", number(size, "height", 16));
            sheets.put(i, new Sheet(png, w, h, height));
            width = Math.max(width, w);
            height += h;
        }
    }

    private static int texture(JsonObject face) {
        JsonElement t = face.get("texture");
        boolean known =
                t != null && t.isJsonPrimitive() && t.getAsJsonPrimitive().isNumber();
        return known ? t.getAsInt() : -1;
    }

    /** How far down the picture of this texture begins. */
    private double top(int texture) {
        Sheet s = sheets.get(texture);
        return s == null ? 0 : s.top();
    }

    // --- bones and cubes ---

    private void bone(JsonObject node, String parent) {
        JsonObject group = groups.getOrDefault(text(node, "uuid", ""), node);
        if (!flag(group, "export", true)) return;
        String base = text(group, "name", "bone").strip(), name = base;
        for (int i = 2; !taken.add(name); i++) name = base + i;
        names.put(text(node, "uuid", name), name);
        JsonObject out = new JsonObject();
        out.addProperty("name", name);
        if (parent != null) out.addProperty("parent", parent);
        double[] at = place(group, "origin"), turn = three(group, "rotation");
        out.add("pivot", three(-at[0], at[1], at[2]));
        if (any(turn)) out.add("rotation", three(-turn[0], -turn[1], turn[2]));
        bones.add(out);
        JsonArray cubes = new JsonArray();
        for (JsonElement child : list(node, "children")) {
            if (child.isJsonObject()) bone(child.getAsJsonObject(), name);
            else cube(elements.get(child.getAsString()), cubes);
        }
        if (!cubes.isEmpty()) out.add("cubes", cubes);
    }

    private void cube(JsonObject e, JsonArray to) {
        if (e == null || !flag(e, "export", true)) return;
        String type = text(e, "type", "cube");
        if (!type.equals("cube")) {
            if (type.equals("mesh")) left++;
            return;
        }
        double[] a = place(e, "from"), b = place(e, "to"), at = place(e, "origin"), turn = three(e, "rotation");
        JsonObject out = new JsonObject();
        out.add("origin", three(-b[0], a[1], a[2]));
        out.add("size", three(b[0] - a[0], b[1] - a[1], b[2] - a[2]));
        if (number(e, "inflate", 0) != 0) out.addProperty("inflate", number(e, "inflate", 0));
        if (any(turn)) {
            out.add("pivot", three(-at[0], at[1], at[2]));
            out.add("rotation", three(-turn[0], -turn[1], turn[2]));
        }
        JsonObject faces = object(e, "faces");
        if (flag(e, "box_uv", flag(object(project, "meta"), "box_uv", false))) {
            int texture = -1;
            for (String side : faces.keySet()) texture = Math.max(texture, texture(faces.getAsJsonObject(side)));
            JsonArray uv = list(e, "uv_offset");
            double u = uv.size() == 2 ? uv.get(0).getAsDouble() : 0;
            double v = uv.size() == 2 ? uv.get(1).getAsDouble() : 0;
            out.add("uv", numbers(u, v + top(texture)));
            if (flag(e, "mirror_uv", false)) out.addProperty("mirror", true);
        } else out.add("uv", faces(faces));
        to.add(out);
    }

    private JsonObject faces(JsonObject faces) {
        JsonObject out = new JsonObject();
        for (String side : faces.keySet()) {
            JsonObject face = faces.getAsJsonObject(side);
            JsonArray uv = list(face, "uv");
            boolean hidden = face.has("texture") && face.get("texture").isJsonNull();
            if (hidden || uv.size() != 4) continue;
            double u = uv.get(0).getAsDouble(), v = uv.get(1).getAsDouble() + top(texture(face));
            double w = uv.get(2).getAsDouble() - uv.get(0).getAsDouble();
            double h = uv.get(3).getAsDouble() - uv.get(1).getAsDouble();
            boolean flat = side.equals("up") || side.equals("down"); // drawn from the opposite corner
            JsonObject f = new JsonObject();
            f.add("uv", flat ? numbers(u + w, v + h) : numbers(u, v));
            f.add("uv_size", flat ? numbers(-w, -h) : numbers(w, h));
            if (number(face, "rotation", 0) != 0) f.addProperty("uv_rotation", (int) number(face, "rotation", 0));
            out.add(side, f);
        }
        return out;
    }

    /** Blocks are drawn from the corner, everything else from the middle. */
    private double[] place(JsonObject o, String key) {
        double[] p = three(o, key);
        return block ? new double[] {p[0] - 8, p[1], p[2] - 8} : p;
    }

    // --- reading ---

    private static int major(String version) {
        String n = version.replaceAll("\\D.*", "");
        return n.isEmpty() ? 4 : Integer.parseInt(n);
    }

    static JsonObject object(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
    }

    static JsonArray list(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    static String text(JsonObject o, String key, String other) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : other;
    }

    static double number(JsonObject o, String key, double other) {
        JsonElement e = o.get(key);
        return e instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : other;
    }

    private static double positive(JsonObject o, String key, double other) {
        double n = number(o, key, other);
        return n > 0 ? n : other;
    }

    private static boolean flag(JsonObject o, String key, boolean other) {
        return o.get(key) instanceof JsonPrimitive p && p.isBoolean() ? p.getAsBoolean() : other;
    }

    private static double[] three(JsonObject o, String key) {
        JsonArray a = list(o, key);
        double[] out = new double[3];
        for (int i = 0; i < 3 && i < a.size(); i++) out[i] = a.get(i).getAsDouble();
        return out;
    }

    private static boolean any(double[] v) {
        return v[0] != 0 || v[1] != 0 || v[2] != 0;
    }

    private static JsonArray three(double x, double y, double z) {
        return numbers(x, y, z);
    }

    static JsonArray numbers(double... all) {
        JsonArray out = new JsonArray();
        for (double d : all) out.add(Math.round(d * 1e4) / 1e4 + 0.0);
        return out;
    }

    /** Names of animations as the story uses them: "animation.wolf.Walk 2" is "walk_2". */
    static String move(String name) {
        String s = name.strip().toLowerCase(java.util.Locale.ROOT);
        if (s.startsWith("animation.")) s = s.substring(s.lastIndexOf('.') + 1);
        s = s.replaceAll("[^a-z0-9_]+", "_").replaceAll("^_+|_+$", "");
        return s.isEmpty() ? "move" : s;
    }

    /** The same file of animations with names a story can use. */
    static JsonObject named(JsonObject moves) {
        JsonObject out = new JsonObject(), all = new JsonObject();
        for (var e : object(moves, "animations").entrySet()) all.add(free(all, move(e.getKey())), e.getValue());
        out.addProperty("format_version", "1.8.0");
        out.add("animations", all);
        return out;
    }

    static String free(JsonObject all, String name) {
        String out = name;
        for (int i = 2; all.has(out); i++) out = name + "_" + i;
        return out;
    }

    static List<String> names(JsonObject moves) {
        return new ArrayList<>(object(moves, "animations").keySet());
    }
}
