package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A story document as editable rows (D16): any JSON the data format allows, shown as a tree.
 * Text keys are edited as the text itself; new text fields get keys made for them.
 */
final class DocTree {
    /** One visible line. {@code key} is set in objects, {@code index} in arrays. */
    record Row(String path, int depth, JsonElement value, JsonElement parent, String key, int index) {
        boolean container() {
            return value.isJsonObject() || value.isJsonArray() && !numbers(value);
        }

        String name() {
            return key != null ? key : "#" + (index + 1);
        }
    }

    /** A position or a rotation: shown and edited as one line. */
    static boolean numbers(JsonElement v) {
        if (!v.isJsonArray() || v.getAsJsonArray().isEmpty()) return false;
        for (JsonElement e : v.getAsJsonArray()) {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return false;
        }
        return true;
    }

    private static String list(JsonElement numbers) {
        String s = numbers.toString();
        return s.substring(1, s.length() - 1).replace(",", ", ");
    }

    final String kind;
    final String id;
    final String ns;
    final JsonObject doc;
    /** Text in the author's language by key. */
    final Map<String, String> text = new HashMap<>();

    final Set<String> changedText = new HashSet<>(), newKeys = new HashSet<>(), collapsed = new HashSet<>();
    final Map<String, String> errors = new HashMap<>();
    final History history = new History();
    /** The line a new document begins with being asked for. */
    String begun;
    /** What waits until this document is on the server: whatever names it, for one. */
    Runnable arrived = () -> {};

    boolean dirty;
    Suggest.Known known;

    /** What a new document begins with only because its list may not be empty: the first real thing takes its place. */
    private record Sample(String list, JsonElement is, String words) {}

    private Sample sample;

    private Sample sample(String list) {
        JsonElement first = doc.getAsJsonArray(list).get(0);
        String key = Suggest.text(first.getAsJsonObject(), "text");
        return new Sample(list, first.deepCopy(), text.getOrDefault(key, ""));
    }

    void begins(String list) {
        sample = sample(list);
    }

    DocTree(String kind, String id, JsonObject doc) {
        this.kind = kind;
        this.id = id;
        this.ns = id.substring(0, id.indexOf(':'));
        this.doc = doc;
        DocOrder.tidy(doc);
        // long lists start folded so the outline is readable, and the numbers of a place
        if (kind.equals("trigger")) collapsed.add("shape");
        if (doc.has("nodes")) foldChildren("nodes", doc.getAsJsonArray("nodes"));
        if (doc.has("objectives")) foldChildren("objectives", doc.getAsJsonArray("objectives"));
    }

    /** A document as the server sent it, with its text. */
    static DocTree from(JsonObject d) {
        DocTree tree = new DocTree(d.get("kind").getAsString(), d.get("id").getAsString(), d.getAsJsonObject("doc"));
        d.getAsJsonObject("text")
                .entrySet()
                .forEach(e -> tree.text.put(e.getKey(), e.getValue().getAsString()));
        return tree;
    }

    private void foldChildren(String path, JsonArray array) {
        for (int i = 0; i < array.size(); i++) collapsed.add(path + "[" + i + "]");
    }

    List<Row> rows() {
        List<Row> out = new ArrayList<>();
        doc.entrySet().forEach(e -> walk(out, e.getKey(), 0, e.getValue(), doc, e.getKey(), -1));
        return out;
    }

    private void walk(List<Row> out, String path, int depth, JsonElement v, JsonElement parent, String key, int index) {
        out.add(new Row(path, depth, v, parent, key, index));
        if (collapsed.contains(path) || numbers(v)) return;
        if (v.isJsonObject()) {
            v.getAsJsonObject()
                    .entrySet()
                    .forEach(e -> walk(out, path + "." + e.getKey(), depth + 1, e.getValue(), v, e.getKey(), -1));
        } else if (v.isJsonArray()) {
            JsonArray a = v.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) walk(out, path + "[" + i + "]", depth + 1, a.get(i), v, null, i);
        }
    }

    static boolean isTextKey(JsonElement v) {
        return v.isJsonPrimitive()
                && v.getAsJsonPrimitive().isString()
                && v.getAsString().startsWith("mce.story.");
    }

    /** What the row shows after its name. */
    String display(Row r) {
        JsonElement v = r.value();
        if (isTextKey(v)) return "\"" + text.getOrDefault(v.getAsString(), "") + "\"";
        if (v.isJsonObject()) {
            JsonObject o = v.getAsJsonObject();
            StringBuilder s = new StringBuilder();
            if (o.has("id")) s.append(o.get("id").getAsString()).append(' ');
            for (String k : new String[] {"type", "kind", "action"}) {
                if (o.has(k) && o.get(k).isJsonPrimitive())
                    s.append('(').append(o.get(k).getAsString()).append(") ");
            }
            if (o.has("text") && isTextKey(o.get("text")))
                s.append("\"")
                        .append(text.getOrDefault(o.get("text").getAsString(), ""))
                        .append("\"");
            return s.toString();
        }
        if (numbers(v)) return list(v);
        if (v.isJsonArray()) return "[" + v.getAsJsonArray().size() + "]";
        return v.toString();
    }

    /** Text to put in the edit box for a row. */
    String editText(Row r) {
        JsonElement v = r.value();
        if (isTextKey(v)) return text.getOrDefault(v.getAsString(), "");
        if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) return v.getAsString();
        if (numbers(v)) return list(v);
        return v.toString();
    }

    /** Applies typed input to a row; text fields keep their key and change the text. */
    void set(Row r, String input) {
        JsonElement old = r.value();
        boolean words = old.isJsonPrimitive() && old.getAsJsonPrimitive().isString();
        // a number or a list cannot be nothing: an emptied field leaves it as it was
        if (input.isBlank() && !words) return;
        history.remember(this);
        if (isTextKey(old)) {
            text.put(old.getAsString(), input);
            changedText.add(old.getAsString());
            dirty = true;
            return;
        }
        JsonElement next;
        if (r.key() != null
                && Templates.TEXT_FIELDS.contains(r.key())
                && old.isJsonPrimitive()
                && old.getAsJsonPrimitive().isString()) {
            next = new JsonPrimitive(newKey(r.key(), input));
        } else if (old.isJsonPrimitive() && old.getAsJsonPrimitive().isString()) {
            next = new JsonPrimitive(input);
        } else if (numbers(old) && !input.contains("[")) {
            next = parse("[" + input.strip().replaceAll("[\\s,;]+", ",") + "]");
        } else {
            next = parse(input);
        }
        replace(r, next);
    }

    void toggle(Row r) {
        if (r.value().isJsonPrimitive() && r.value().getAsJsonPrimitive().isBoolean()) {
            replace(r, new JsonPrimitive(!r.value().getAsBoolean()));
        }
    }

    void replace(Row r, JsonElement next) {
        history.remember(this);
        if (r.parent().isJsonObject()) {
            r.parent().getAsJsonObject().add(r.key(), next);
            Pieces.fit(this, r);
        } else {
            r.parent().getAsJsonArray().set(r.index(), next);
        }
    }

    void remove(Row r) {
        history.remember(this);
        if (r.parent().isJsonObject()) {
            r.parent().getAsJsonObject().remove(r.key());
        } else {
            String list = listPath(r);
            if (list != null) DocOrder.shift(collapsed, list, r.index(), -1);
            collapsed.remove(r.path());
            r.parent().getAsJsonArray().remove(r.index());
        }
    }

    /** A copy of a list element right after it: new ids and new text keys, with the same words. */
    String duplicate(Row r) {
        if (!r.parent().isJsonArray()) return null;
        JsonArray a = r.parent().getAsJsonArray();
        if (r.index() < 0 || r.index() >= a.size()) return null;
        String list = listPath(r);
        if (list == null) return null;
        history.remember(this);
        int at = r.index() + 1;
        DocOrder.shift(collapsed, list, at, 1);
        JsonElement made = DocCopy.of(this, a.get(r.index()).deepCopy());
        a.add(made);
        for (int i = a.size() - 1; i > at; i--) a.set(i, a.get(i - 1));
        a.set(at, made);
        return list + "[" + at + "]";
    }

    private static String listPath(Row r) {
        int at = r.path().lastIndexOf('[');
        return at <= 0 ? null : r.path().substring(0, at);
    }

    void moveUp(Row r) {
        if (!r.parent().isJsonArray() || r.index() == 0) return;
        history.remember(this);
        JsonArray a = r.parent().getAsJsonArray();
        JsonElement prev = a.get(r.index() - 1);
        a.set(r.index() - 1, a.get(r.index()));
        a.set(r.index(), prev);
    }

    /** Adds a copy of the last element (new ids and text keys), or an empty string to an empty list. */
    void append(Row r) {
        history.remember(this);
        JsonArray a = r.value().getAsJsonArray();
        JsonElement copy =
                a.isEmpty() ? new JsonPrimitive("") : DocCopy.of(this, a.get(a.size() - 1).deepCopy());
        a.add(copy);
        collapsed.remove(r.path());
    }

    /** Takes the answer to a save: marks the lines with problems; true if the document is saved now. */
    boolean applyResult(JsonObject r) {
        errors.clear();
        r.getAsJsonArray("issues")
                .forEach(i -> errors.put(
                        i.getAsJsonObject().get("path").getAsString(),
                        i.getAsJsonObject().get("message").getAsString()));
        if (!r.get("message").getAsString().equals("mce.editor.saved:" + id)) return false;
        saved();
        return true;
    }

    /** All of it is on the server now. */
    void saved() {
        dirty = false;
        changedText.clear();
        newKeys.clear();
    }

    /** The whole document as a row, so fields can be added to it too. */
    Row root() {
        return new Row("", -1, doc, null, "", -1);
    }

    void put(Row r, String name, JsonElement value) {
        history.remember(this);
        r.value().getAsJsonObject().add(name, value);
        collapsed.remove(r.path());
    }

    /** @return where in the list it is */
    int add(Row r, JsonElement element) {
        history.remember(this);
        DocOrder.tidy(element);
        JsonArray list = r.value().getAsJsonArray();
        if (sample != null && r.path().equals(sample.list) && list.size() == 1 && sample.equals(sample(sample.list))) list.remove(0);
        list.add(element);
        if (kind.equals("scene")) SceneKeys.duration(doc, SceneKeys.duration(doc)); // room for a new key
        collapsed.remove(r.path());
        return list.size() - 1;
    }

    /** {@code name: value} (value as JSON, or as plain text when it does not parse). */
    void addField(Row r, String input) {
        int colon = input.indexOf(':');
        if (colon <= 0) return;
        history.remember(this);
        String name = input.substring(0, colon).strip();
        String raw = input.substring(colon + 1).strip();
        JsonElement value = Templates.TEXT_FIELDS.contains(name) ? new JsonPrimitive(newKey(name, raw)) : parse(raw);
        r.value().getAsJsonObject().add(name, value);
        collapsed.remove(r.path());
    }

    /**
     * Adds a node. With a node selected it goes right after it and takes over its link, so the
     * story stays connected: selected -> new -> what selected pointed to.
     */
    int addNode(JsonObject node, String selectedPath) {
        history.remember(this);
        JsonArray nodes = doc.getAsJsonArray("nodes");
        String newId = node.get("id").getAsString();
        int at = nodes.size();
        if (selectedPath != null && selectedPath.startsWith("nodes[")) {
            int i = Integer.parseInt(selectedPath.substring(6, selectedPath.indexOf(']')));
            JsonObject sel = nodes.get(i).getAsJsonObject();
            if (sel.has("next") && sel.get("next").isJsonPrimitive()) {
                if (node.has("next")) node.add("next", sel.get("next"));
                sel.addProperty("next", newId);
            }
            at = i + 1;
        }
        JsonArray copy = new JsonArray();
        for (int i = 0; i < nodes.size(); i++) {
            if (i == at) copy.add(node);
            copy.add(nodes.get(i));
        }
        if (at == nodes.size()) copy.add(node);
        doc.add("nodes", copy);
        DocOrder.tidy(node);
        return at;
    }

    /** Where the name of the document is kept: in its own title, else beside it (D137). */
    String called() {
        for (String field : new String[] {"title", "name"})
            if (doc.has(field) && doc.get(field).isJsonPrimitive() && !kind.equals("scene"))
                return doc.get(field).getAsString();
        return "mce.story." + ns + ".called." + kind + "."
                + id.substring(id.indexOf(':') + 1).replace('/', '.');
    }

    /** The name the author gave, or the id in plain letters. */
    String name() {
        String own = text.getOrDefault(called(), "");
        return own.isBlank() ? DocWords.plain(id) : own;
    }

    void call(String name) {
        if (!text.containsKey(called())) newKeys.add(called());
        text.put(called(), name);
        changedText.add(called());
        dirty = true;
    }

    /** A key not used yet: mce.story.<ns>.<id path>.<field><n>, with its first text. */
    String newKey(String field, String value) {
        String base =
                "mce.story." + ns + "." + id.substring(id.indexOf(':') + 1).replace('/', '.') + "."
                        + field.toLowerCase(java.util.Locale.ROOT); // keys are lower case
        int n = 1;
        while (text.containsKey(base + n)) n++;
        String key = base + n;
        text.put(key, value);
        changedText.add(key);
        newKeys.add(key);
        dirty = true;
        return key;
    }

    private static JsonElement parse(String s) {
        try {
            return JsonParser.parseString(s);
        } catch (RuntimeException e) {
            return new JsonPrimitive(s);
        }
    }

    /** The text to send with a save: changed lines for the author's locale, new ones in en_us too. */
    JsonObject textPayload(String locale) {
        JsonObject out = new JsonObject();
        JsonObject mine = new JsonObject();
        changedText.forEach(k -> mine.addProperty(k, text.getOrDefault(k, "")));
        out.add(locale, mine);
        if (!locale.equals("en_us")) {
            JsonObject en = new JsonObject();
            newKeys.forEach(k -> en.addProperty(k, text.getOrDefault(k, "")));
            if (en.size() > 0) out.add("en_us", en);
        }
        return out;
    }
}
