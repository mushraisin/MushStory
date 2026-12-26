package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Optional;

/** What can be set for one kind of particles (D61): each with its usual value and its limits. */
final class EffectFields {
    enum Kind {
        NUMBER,
        TICKS,
        THREE,
        FLAG,
        COLOR,
        AREA,
        PICTURE
    }

    enum Tab {
        LOOK,
        BIRTH,
        MOTION
    }

    /**
     * @param usual what is meant when the document says nothing
     * @param step how much one dot of the mouse changes it
     */
    record Field(Tab tab, String name, Kind kind, double usual, double min, double max, double step) {
        boolean number() {
            return kind == Kind.NUMBER || kind == Kind.TICKS || kind == Kind.THREE;
        }
    }

    static final List<Field> ALL = List.of(
            of(Tab.LOOK, "picture", Kind.PICTURE),
            new Field(Tab.LOOK, "frames", Kind.NUMBER, 1, 1, 16, 0.05),
            of(Tab.LOOK, "color", Kind.COLOR),
            of(Tab.LOOK, "colorEnd", Kind.COLOR),
            new Field(Tab.LOOK, "alpha", Kind.NUMBER, 1, 0, 1, 0.01),
            new Field(Tab.LOOK, "size", Kind.NUMBER, 0.2, 0, 16, 0.01),
            new Field(Tab.LOOK, "sizeEnd", Kind.NUMBER, 0.2, 0, 16, 0.01),
            new Field(Tab.LOOK, "spin", Kind.NUMBER, 0, -3600, 3600, 2),
            of(Tab.LOOK, "glow", Kind.FLAG),
            of(Tab.LOOK, "flat", Kind.FLAG),
            of(Tab.BIRTH, "burst", Kind.FLAG),
            new Field(Tab.BIRTH, "count", Kind.NUMBER, 20, 1, 400, 0.5),
            new Field(Tab.BIRTH, "every", Kind.TICKS, 0, 0, 1200, 1),
            new Field(Tab.BIRTH, "delay", Kind.TICKS, 0, 0, 1200, 1),
            new Field(Tab.BIRTH, "life", Kind.TICKS, 20, 1, 600, 1),
            of(Tab.BIRTH, "from", Kind.AREA),
            new Field(Tab.BIRTH, "area", Kind.THREE, 0, 0, 64, 0.02),
            new Field(Tab.MOTION, "way", Kind.THREE, 0, -60, 60, 0.02),
            new Field(Tab.MOTION, "wild", Kind.NUMBER, 0, 0, 60, 0.02),
            new Field(Tab.MOTION, "out", Kind.NUMBER, 0, -60, 60, 0.02),
            new Field(Tab.MOTION, "fall", Kind.NUMBER, 0, -60, 60, 0.05),
            new Field(Tab.MOTION, "slow", Kind.NUMBER, 0, 0, 20, 0.02),
            new Field(Tab.MOTION, "swirl", Kind.NUMBER, 0, -20, 20, 0.01),
            new Field(Tab.MOTION, "sway", Kind.NUMBER, 0, 0, 4, 0.01),
            of(Tab.MOTION, "follow", Kind.FLAG));

    private static Field of(Tab tab, String name, Kind kind) {
        return new Field(tab, name, kind, 0, 0, 0, 0);
    }

    private EffectFields() {}

    /** Those that mean something for this layer. */
    static List<Field> shown(Tab tab, JsonObject layer) {
        return ALL.stream()
                .filter(f -> f.tab == tab
                        && !(f.name.equals("every") && !flag(layer, "burst"))
                        && !(f.name.equals("frames") && !layer.has("picture")))
                .toList();
    }

    static boolean flag(JsonObject layer, String name) {
        return layer.has(name) && layer.get(name).getAsBoolean();
    }

    /** {@code axis}: which of three numbers, or -1. */
    static double number(JsonObject layer, Field f, int axis) {
        JsonElement e = layer.get(f.name.equals("sizeEnd") && !layer.has("sizeEnd") ? "size" : f.name);
        if (e == null) return f.usual;
        return axis < 0 ? e.getAsDouble() : e.getAsJsonArray().get(axis).getAsDouble();
    }

    static double[] three(JsonObject layer, String name) {
        double[] out = new double[3];
        if (layer.has(name))
            for (int i = 0; i < 3; i++)
                out[i] = layer.getAsJsonArray(name).get(i).getAsDouble();
        return out;
    }

    /** What is as usual is not written down. */
    static void set(JsonObject layer, Field f, int axis, double to) {
        double v = Math.clamp(to, f.min, f.max);
        boolean whole = f.kind == Kind.TICKS || f.name.equals("count");
        v = whole ? Math.round(v) : Math.round(v * 100) / 100.0;
        if (axis >= 0) {
            double[] all = three(layer, f.name);
            all[axis] = v;
            three(layer, f.name, all);
        } else if (v == f.usual && !f.name.equals("sizeEnd")) layer.remove(f.name);
        else layer.add(f.name, whole ? new JsonPrimitive((int) v) : new JsonPrimitive(v));
    }

    static void three(JsonObject layer, String name, double[] v) {
        if (v[0] == 0 && v[1] == 0 && v[2] == 0) {
            layer.remove(name);
            return;
        }
        JsonArray a = new JsonArray();
        for (double x : v) a.add(Math.round(x * 100) / 100.0);
        layer.add(name, a);
    }

    static Optional<Integer> color(JsonObject layer, String name) {
        return layer.has(name)
                ? Optional.of(Integer.parseInt(layer.get(name).getAsString().substring(1), 16) & 0xFFFFFF)
                : Optional.empty();
    }

    static Field field(String name) {
        return ALL.stream().filter(f -> f.name.equals(name)).findFirst().orElseThrow();
    }
}
