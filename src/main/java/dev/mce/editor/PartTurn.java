package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** A part of a document that can be of several kinds becomes another one. */
final class PartTurn {
    private PartTurn() {}

    /** The same part of another kind; a place stays where it was. */
    static JsonObject turned(DocTree.Row r, String kind) {
        JsonObject o = new JsonObject();
        if (r.path().matches(Form.STORY_REF)) {
            o.add(kind, r.value().getAsJsonObject().get(Form.kind(r)));
            return o;
        }
        if (r.path().matches(Form.MODEL)) {
            o.addProperty("kind", kind);
            if (kind.equals("geckolib")) {
                o.addProperty("model", "mystory:mce/models/model.geo.json");
            }
            return o;
        }
        JsonObject old = r.value().getAsJsonObject().getAsJsonObject(Form.kind(r)), now = new JsonObject();
        if (kind.equals("box")) {
            JsonArray c = old.getAsJsonArray("center"), min = new JsonArray(), max = new JsonArray();
            double by = old.get("radius").getAsDouble();
            for (int i = 0; i < 3; i++) {
                min.add(c.get(i).getAsDouble() - by);
                max.add(c.get(i).getAsDouble() + by);
            }
            now.add("min", min);
            now.add("max", max);
        } else {
            JsonArray min = old.getAsJsonArray("min"), max = old.getAsJsonArray("max"), c = new JsonArray();
            double by = 0.5;
            for (int i = 0; i < 3; i++) {
                double a = min.get(i).getAsDouble(), b = max.get(i).getAsDouble();
                c.add((a + b) / 2);
                by = Math.max(by, Math.abs(b - a) / 2);
            }
            now.add("center", c);
            now.addProperty("radius", by);
        }
        o.add(kind, now);
        return o;
    }
}
