package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * A dialogue document as boxes and arrows (D32). Works on the JSON itself, so what the canvas does
 * not know about stays as it is; places of the boxes are kept under {@code editor.nodes}.
 */
final class DialogueGraph {
    static final int WIDTH = 150;
    static final int COLUMN = WIDTH + 50;
    private static final int GAP = 18;

    /** A way out of a node: {@code holder.key} names the next one. */
    record Port(JsonObject holder, String key, Kind kind) {
        enum Kind {
            NEXT,
            OPTION,
            CASE,
            ELSE,
            TIMEOUT
        }

        String target() {
            return holder.has(key) ? holder.get(key).getAsString() : "";
        }
    }

    private final DocTree tree;

    DialogueGraph(DocTree tree) {
        this.tree = tree;
    }

    JsonArray nodes() {
        return tree.doc.getAsJsonArray("nodes");
    }

    JsonObject node(int i) {
        return nodes().get(i).getAsJsonObject();
    }

    static String text(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    int index(String id) {
        for (int i = 0; i < nodes().size(); i++) if (text(node(i), "id").equals(id)) return i;
        return -1;
    }

    String entry() {
        return text(tree.doc, "entry");
    }

    static List<Port> ports(JsonObject node) {
        List<Port> out = new ArrayList<>();
        switch (text(node, "type")) {
            case "end" -> {}
            case "choice" -> {
                for (JsonElement o : list(node, "options"))
                    out.add(new Port(o.getAsJsonObject(), "next", Port.Kind.OPTION));
                if (node.has("timeoutNext")) out.add(new Port(node, "timeoutNext", Port.Kind.TIMEOUT));
            }
            case "branch" -> {
                for (JsonElement c : list(node, "cases"))
                    out.add(new Port(c.getAsJsonObject(), "next", Port.Kind.CASE));
                out.add(new Port(node, "else", Port.Kind.ELSE));
            }
            default -> {
                out.add(new Port(node, "next", Port.Kind.NEXT));
                if (node.has("timeoutNext")) out.add(new Port(node, "timeoutNext", Port.Kind.TIMEOUT));
            }
        }
        return out;
    }

    static List<JsonElement> list(JsonObject node, String key) {
        return node.has(key) && node.get(key).isJsonArray()
                ? node.getAsJsonArray(key).asList()
                : List.of();
    }

    // --- places ---

    private JsonObject places() {
        if (!tree.doc.has("editor") || !tree.doc.get("editor").isJsonObject()) tree.doc.add("editor", new JsonObject());
        JsonObject editor = tree.doc.getAsJsonObject("editor");
        if (!editor.has("nodes") || !editor.get("nodes").isJsonObject()) editor.add("nodes", new JsonObject());
        return editor.getAsJsonObject("nodes");
    }

    /** Where every node is; those without a place get one next to what leads to them. */
    Map<String, int[]> layout(ToIntFunction<JsonObject> height) {
        Map<String, int[]> out = new LinkedHashMap<>();
        Map<String, int[]> arranged = null;
        JsonObject kept = tree.doc.has("editor")
                        && tree.doc.get("editor").isJsonObject()
                        && tree.doc.getAsJsonObject("editor").has("nodes")
                ? places()
                : new JsonObject();
        for (int i = 0; i < nodes().size(); i++) {
            String id = text(node(i), "id");
            if (kept.has(id)
                    && kept.get(id).isJsonArray()
                    && kept.getAsJsonArray(id).size() == 2) {
                JsonArray at = kept.getAsJsonArray(id);
                out.put(id, new int[] {at.get(0).getAsInt(), at.get(1).getAsInt()});
            } else {
                if (arranged == null) arranged = arrange(height);
                out.put(id, arranged.get(id));
            }
        }
        return out;
    }

    void place(String id, int x, int y) {
        JsonArray at = new JsonArray();
        at.add(x);
        at.add(y);
        places().add(id, at);
    }

    /** A new part stands right of another one, what was there moves on. */
    void room(String id, String left) {
        JsonArray at = places().getAsJsonArray(left);
        if (at == null) {
            places().remove(id); // it finds its place by itself
            return;
        }
        int x = at.get(0).getAsInt() + COLUMN, y = at.get(1).getAsInt();
        for (String other : List.copyOf(places().keySet())) {
            JsonArray a = places().getAsJsonArray(other);
            if (a.get(0).getAsInt() >= x - 20) place(other, a.get(0).getAsInt() + COLUMN, a.get(1).getAsInt());
        }
        place(id, x, y);
    }

    /** The author has moved something. */
    boolean placed() {
        return tree.doc.get("editor") instanceof JsonObject e && e.get("nodes") instanceof JsonObject n && !n.isEmpty();
    }

    /** Who said something last. */
    String speaker() {
        String who = "";
        for (int i = 0; i < nodes().size(); i++) if (node(i).has("speaker")) who = text(node(i), "speaker");
        return who;
    }

    /** Forgets all places, so the nodes line up by themselves. */
    void forgetPlaces() {
        if (tree.doc.has("editor") && tree.doc.get("editor").isJsonObject())
            tree.doc.getAsJsonObject("editor").remove("nodes");
        if (tree.doc.has("editor") && tree.doc.getAsJsonObject("editor").isEmpty()) tree.doc.remove("editor");
    }

    /** Columns by the number of steps from the start; nodes nothing leads to stand below. */
    private Map<String, int[]> arrange(ToIntFunction<JsonObject> height) {
        Map<String, Integer> depth = new HashMap<>();
        List<List<String>> columns = new ArrayList<>();
        Deque<String> queue = new ArrayDeque<>(List.of(entry()));
        depth.put(entry(), 0);
        while (!queue.isEmpty()) {
            String id = queue.poll();
            int i = index(id);
            if (i < 0) continue;
            int d = depth.get(id);
            while (columns.size() <= d) columns.add(new ArrayList<>());
            columns.get(d).add(id);
            for (Port p : ports(node(i))) if (depth.putIfAbsent(p.target(), d + 1) == null) queue.add(p.target());
        }
        Map<String, int[]> out = new HashMap<>();
        int lowest = 0;
        for (int d = 0; d < columns.size(); d++) {
            int y = 0;
            for (String id : columns.get(d)) {
                // not above what leads here, so arrows mostly go straight
                for (int i = 0; i < nodes().size() && d > 0; i++) {
                    int[] from = out.get(text(node(i), "id"));
                    if (from == null || from[0] != (d - 1) * COLUMN) continue;
                    if (ports(node(i)).stream().anyMatch(p -> p.target().equals(id))) {
                        y = Math.max(y, from[1]);
                        break;
                    }
                }
                out.put(id, new int[] {d * COLUMN, y});
                y += height.applyAsInt(node(index(id))) + GAP;
            }
            lowest = Math.max(lowest, y);
        }
        int x = 0;
        for (int i = 0; i < nodes().size(); i++) {
            String id = text(node(i), "id");
            if (out.containsKey(id)) continue;
            out.put(id, new int[] {x, lowest + GAP});
            x += COLUMN;
        }
        return out;
    }

    // --- changes; the caller remembers the state before ---

    void connect(Port port, String target) {
        port.holder().addProperty(port.key(), target);
    }

    /** Adds a node at a place; its own way out goes to an end that exists. Returns its index. */
    int add(JsonObject node, int x, int y) {
        String end = "";
        for (int i = 0; i < nodes().size(); i++) if (text(node(i), "type").equals("end")) end = text(node(i), "id");
        for (Port p : ports(node)) if (index(p.target()) < 0 && !end.isEmpty()) connect(p, end);
        DocOrder.tidy(node);
        nodes().add(node);
        place(text(node, "id"), x, y);
        return nodes().size() - 1;
    }

    /** Removes a node; what led to it goes on to where it led, so the talk stays whole. */
    void remove(int i) {
        JsonObject gone = node(i);
        String id = text(gone, "id");
        List<Port> out = ports(gone);
        String next = out.stream()
                .map(Port::target)
                .filter(t -> !t.equals(id) && index(t) >= 0)
                .findFirst()
                .orElse("");
        nodes().remove(i);
        if (tree.doc.has("editor")) places().remove(id);
        if (next.isEmpty()) return;
        for (int n = 0; n < nodes().size(); n++)
            for (Port p : ports(node(n))) if (p.target().equals(id)) connect(p, next);
        if (entry().equals(id)) tree.doc.addProperty("entry", next);
    }

    /** Nodes the talk can get to from its start. */
    Set<String> reached() {
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>(List.of(entry()));
        while (!queue.isEmpty()) {
            String id = queue.poll();
            int i = index(id);
            if (i < 0 || !seen.add(id)) continue;
            ports(node(i)).forEach(p -> queue.add(p.target()));
        }
        return seen;
    }

    /** One more option of a choice or case of a branch; it leads where the first one does. */
    JsonObject grow(EditorKnown known, int index) {
        String list = node(index).has("options") ? "options" : "cases";
        JsonArray all = node(index).getAsJsonArray(list);
        Piece piece = Pieces.elements(tree, "nodes[" + index + "]." + list).get(0);
        JsonObject made = Pieces.make(piece, tree, known, all).getAsJsonObject();
        if (index(text(made, "next")) < 0 && !all.isEmpty())
            made.add("next", all.get(0).getAsJsonObject().get("next"));
        all.add(made);
        return made;
    }
}
