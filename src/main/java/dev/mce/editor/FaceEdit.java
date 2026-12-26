package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.FaceDef;
import dev.mce.data.model.FaceDef.Box;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Changes to the face of a character document (D57): what moves in it and where the skin has it. */
final class FaceEdit {
    /** The parts an author marks, in the order of the buttons; the name is that of the field. */
    enum Part {
        EYES("eyes"),
        PUPILS("pupils"),
        BROWS("brows"),
        MOUTH("mouth");

        final String id;

        Part(String id) {
            this.id = id;
        }

        Optional<List<Box>> of(FaceDef.Marks m) {
            return switch (this) {
                case EYES -> m.eyes();
                case PUPILS -> m.pupils();
                case BROWS -> m.brows();
                case MOUTH -> m.mouth();
            };
        }

        /** Pupils belong to the eyes and have no switch of their own. */
        boolean switched() {
            return this != PUPILS;
        }
    }

    private final DocTree tree;

    FaceEdit(DocTree tree) {
        this.tree = tree;
    }

    private JsonObject model() {
        return tree.doc.getAsJsonObject("model");
    }

    /** The face of a model, the usual one when nothing or something wrong is written. */
    static FaceDef read(JsonObject model) {
        JsonElement face = model.get("face");
        return face == null
                ? FaceDef.USUAL
                : FaceDef.CODEC.parse(JsonOps.INSTANCE, face).result().orElse(FaceDef.USUAL);
    }

    FaceDef face() {
        return read(model());
    }

    boolean on(Part p) {
        FaceDef f = face();
        return switch (p) {
            case EYES, PUPILS -> f.eyes();
            case BROWS -> f.brows();
            case MOUTH -> f.mouth();
        };
    }

    void turn(Part p) {
        boolean on = on(p);
        tree.history.remember(tree);
        JsonObject face = child(model(), "face");
        if (on) face.addProperty(p.id, false);
        else face.remove(p.id);
        tidy();
    }

    /** Several parts at once: when one of them moves, none does afterwards. */
    void turn(boolean on, Part... parts) {
        tree.history.remember(tree);
        JsonObject face = child(model(), "face");
        for (Part p : parts) {
            if (on) face.remove(p.id);
            else face.addProperty(p.id, false);
        }
        tidy();
    }

    /** Marks a part, or with null leaves it to be found in the picture again. */
    void mark(Part p, List<Box> boxes) {
        tree.history.remember(tree);
        JsonObject marks = child(child(model(), "face"), "marks");
        if (boxes == null) marks.remove(p.id);
        else {
            JsonArray all = new JsonArray();
            for (Box b : boxes) {
                JsonArray one = new JsonArray();
                for (float v : new float[] {b.x(), b.y(), b.width(), b.height()}) one.add(number(v));
                all.add(one);
            }
            marks.add(p.id, all);
        }
        // pupils were marked for the eyes as they were
        if (p == Part.EYES) marks.remove(Part.PUPILS.id);
        tidy();
    }

    /** The colour an author gave a part instead of that of the skin. */
    Optional<Integer> color(Part p) {
        FaceDef.Colors c = face().colors();
        return switch (p) {
            case EYES -> c.eyes();
            case PUPILS -> c.pupils();
            case BROWS -> c.brows();
            case MOUTH -> c.mouth();
        };
    }

    /** With null the skin decides again. The step to undo is made by whoever calls. */
    void color(Part p, Integer rgb) {
        JsonObject colors = child(child(model(), "face"), "colors");
        if (rgb == null) colors.remove(p.id);
        else colors.addProperty(p.id, ColorBox.hex(rgb));
        tidy();
    }

    void begin() {
        tree.history.remember(tree);
    }

    private static JsonPrimitive number(float v) {
        return v == Math.rint(v) ? new JsonPrimitive((int) v) : new JsonPrimitive(v);
    }

    private static JsonObject child(JsonObject of, String name) {
        if (!of.has(name) || !of.get(name).isJsonObject()) of.add(name, new JsonObject());
        return of.getAsJsonObject(name);
    }

    private void tidy() {
        JsonObject face = child(model(), "face");
        for (String s : new String[] {"marks", "colors"})
            if (face.has(s) && face.getAsJsonObject(s).isEmpty()) face.remove(s);
        if (face.isEmpty()) model().remove("face");
    }

    /**
     * The boxes of a part after one was drawn: it takes the place of what was on its side of the face.
     *
     * @param both draw the other side too, as in a mirror
     */
    static List<Box> placed(Part p, List<Box> now, Box drawn, boolean both) {
        Box other = drawn.mirrored();
        if (p == Part.MOUTH || both && drawn.meets(other)) return List.of(drawn);
        List<Box> out = new ArrayList<>();
        if (both) out.add(other);
        else
            now.stream()
                    .filter(b -> !b.meets(drawn) && b.onLeft() != drawn.onLeft())
                    .forEach(out::add);
        out.add(drawn);
        out.sort(Comparator.comparingDouble(Box::x));
        return out;
    }
}
