package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.HashSet;
import java.util.Set;

/** A copied part of a document gets ids and text keys of its own, with the same words. */
final class DocCopy {
    private DocCopy() {}

    /** New ids and new text keys in a part that was copied. */
    static JsonElement of(DocTree tree, JsonElement e) {
        Set<String> used = new HashSet<>();
        ids(tree.doc, used);
        return fresh(tree, e, used, true);
    }

    private static void ids(JsonElement e, Set<String> out) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("id")
                    && o.get("id").isJsonPrimitive()
                    && o.get("id").getAsJsonPrimitive().isString())
                out.add(o.get("id").getAsString());
            for (var entry : o.entrySet()) ids(entry.getValue(), out);
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) ids(x, out);
        }
    }

    /** @param own only an element of a list has an id of its own; ids inside it are links to other things */
    private static JsonElement fresh(DocTree tree, JsonElement e, Set<String> used, boolean own) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (own
                    && o.has("id")
                    && o.get("id").isJsonPrimitive()
                    && o.get("id").getAsJsonPrimitive().isString()) {
                String id = freeId(o.get("id").getAsString(), used);
                o.addProperty("id", id);
                used.add(id);
            }
            for (var entry : o.entrySet()) entry.setValue(fresh(tree, entry.getValue(), used, false));
        } else if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) a.set(i, fresh(tree, a.get(i), used, false));
        } else if (DocTree.isTextKey(e)) {
            String old = e.getAsString();
            String field = old.substring(old.lastIndexOf('.') + 1).replaceAll("[0-9]+$", "");
            return new JsonPrimitive(tree.newKey(field.isEmpty() ? "text" : field, tree.text.getOrDefault(old, "")));
        }
        return e;
    }

    /** A free id for a copy: {@code talk_2}, {@code talk_3} and so on. */
    private static String freeId(String id, Set<String> used) {
        String base = id;
        int n = 2;
        int cut = id.lastIndexOf('_');
        if (cut > 0 && cut < id.length() - 1 && id.substring(cut + 1).matches("\\d+")) {
            base = id.substring(0, cut);
            n = Integer.parseInt(id.substring(cut + 1)) + 1;
        }
        String next = base + "_" + n;
        while (used.contains(next)) next = base + "_" + (++n);
        return next;
    }
}
