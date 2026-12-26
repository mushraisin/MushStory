package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/** A document made from another one: the same with other people, at another place, with other words (D124). */
final class Likeness {
    /** Fields that name a place in the world. */
    private static final Set<String> PLACES = Set.of("anchor", "other", "room");

    private Likeness() {}

    /** Characters of the story in it, in the order they come. */
    static List<String> people(JsonObject doc, Collection<String> known) {
        Set<String> out = new LinkedHashSet<>();
        words(doc, "", (field, s) -> {
            if (known.contains(s)) out.add(s);
        });
        return new ArrayList<>(out);
    }

    static List<String> places(JsonObject doc) {
        Set<String> out = new LinkedHashSet<>();
        words(doc, "", (field, s) -> {
            if (PLACES.contains(field)) out.add(s);
        });
        return new ArrayList<>(out);
    }

    /** Every text in it with the name of its field; one in a list has the name of the list. */
    private static void words(JsonElement e, String field, BiConsumer<String, String> to) {
        if (e.isJsonObject()) e.getAsJsonObject().entrySet().forEach(x -> words(x.getValue(), x.getKey(), to));
        else if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> words(x, field, to));
        else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) to.accept(field, e.getAsString());
    }

    /**
     * @param people who stands for whom; {@code places} the same for places
     * @param said whether they say the same; else every line waits for its words
     */
    static DocTree of(DocTree from, String id, Map<String, String> people, Map<String, String> places, boolean said) {
        DocTree made = new DocTree(from.kind, id, new JsonObject());
        Map<String, String> keys = new HashMap<>();
        from.doc.entrySet().forEach(x -> made.doc.add(x.getKey(), x.getValue().deepCopy()));
        change(made.doc, "", (field, s) -> {
            if (DocTree.isTextKey(new JsonPrimitive(s)) && from.text.containsKey(s))
                return keys.computeIfAbsent(s, k -> made.newKey(field(k), said ? from.text.get(k) : "..."));
            if (PLACES.contains(field)) return places.getOrDefault(s, s);
            return people.getOrDefault(s, s);
        });
        made.dirty = true;
        return made;
    }

    /** "title2" was made for a title. */
    private static String field(String key) {
        String s = key.substring(key.lastIndexOf('.') + 1).replaceAll("[0-9]+$", "");
        return s.isEmpty() ? "text" : s;
    }

    private interface To {
        String of(String field, String was);
    }

    private static JsonElement change(JsonElement e, String field, To to) {
        if (e.isJsonObject())
            e.getAsJsonObject().entrySet().forEach(x -> x.setValue(change(x.getValue(), x.getKey(), to)));
        else if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) a.set(i, change(a.get(i), field, to));
        } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString())
            return new JsonPrimitive(to.of(field, e.getAsString()));
        return e;
    }
}
