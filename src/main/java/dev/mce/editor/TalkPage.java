package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.editor.DialogueGraph.Port;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A talk as a page that is read from above to below (D150): every part once, an answer with what follows it
 * further in, and where the ways meet again the page goes on as before.
 */
final class TalkPage {
    /** Above everything. */
    static final Row TOP = new Row(null, -1, null, 0, 0, null, "");

    enum Kind {
        /** A part of the talk. */
        PART,
        /** What is said while somebody is waited for. */
        REMINDER,
        /** The same line in other words, when something is so (D176). */
        OTHER,
        /** An answer, a condition, or what happens when nobody came. */
        WAY,
        /** It goes on with a part that stands somewhere else on the page. */
        GOTO,
        /** Nothing leads to what is below. */
        LOST
    }

    /**
     * @param node which part it is about
     * @param way the way it begins, null for all but {@link Kind#WAY}
     * @param item which of the reminders or of the other words
     * @param after the arrow something is hung on that is put in below; null when nothing can follow
     * @param before what is put in below comes before this part, where several ways meet; else ""
     */
    record Row(Kind kind, int node, Port way, int item, int depth, Port after, String before) {
        /** Something can be put in below. */
        boolean open() {
            return this == TOP || after != null || !before.isEmpty();
        }
    }

    private final DialogueGraph graph;
    private final List<Row> rows = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();

    private TalkPage(DialogueGraph graph) {
        this.graph = graph;
    }

    static List<Row> of(DialogueGraph graph) {
        TalkPage p = new TalkPage(graph);
        p.walk(graph.entry(), Set.of(), 0, null);
        p.lost();
        return p.rows;
    }

    private void walk(String id, Set<String> stop, int depth, Port from) {
        while (!stop.contains(id)) {
            int i = graph.index(id);
            if (i < 0) return;
            if (!seen.add(id)) {
                rows.add(new Row(Kind.GOTO, i, null, 0, depth, from, ""));
                return;
            }
            JsonObject n = graph.node(i);
            List<Port> ports = DialogueGraph.ports(n);
            if (depth == 0 && rows.isEmpty() && DialogueGraph.text(n, "type").equals("start")) {
                id = DialogueGraph.text(n, "next"); // there is nothing to say about it
                continue;
            }
            Port next = ports.stream()
                    .filter(p -> p.kind() == Port.Kind.NEXT)
                    .findFirst()
                    .orElse(null);
            if (next != null) {
                rows.add(new Row(Kind.PART, i, null, 0, depth, next, ""));
                for (int k = 0; k < DialogueGraph.list(n, "says").size(); k++)
                    rows.add(new Row(Kind.REMINDER, i, null, k, depth, next, ""));
                for (int k = 0; k < DialogueGraph.list(n, "instead").size(); k++)
                    rows.add(new Row(Kind.OTHER, i, null, k, depth, next, ""));
                ways(i, ports.stream().filter(p -> p != next).toList(), with(stop, next.target()), depth);
                from = next;
                id = next.target();
                continue;
            }
            String meet = meet(ports);
            rows.add(new Row(Kind.PART, i, null, 0, depth, null, meet));
            ways(i, ports, with(stop, meet), depth);
            if (meet.isEmpty()) return;
            from = null;
            id = meet;
        }
    }

    private void ways(int node, List<Port> ports, Set<String> stop, int depth) {
        for (Port p : ports) {
            rows.add(new Row(Kind.WAY, node, p, 0, depth, p, ""));
            walk(p.target(), stop, depth + 1, p);
        }
    }

    private static Set<String> with(Set<String> all, String one) {
        Set<String> out = new HashSet<>(all);
        out.add(one);
        return out;
    }

    /** The first part all the ways come to; one that only goes back is not asked. */
    private String meet(List<Port> ports) {
        Set<String> common = null;
        for (Port p : ports) {
            Set<String> all = ahead(p.target());
            if (all.isEmpty()) continue;
            if (common == null) common = all;
            else common.retainAll(all);
        }
        return common == null || common.isEmpty() ? "" : common.iterator().next();
    }

    /** What comes from there on and is not on the page yet, the nearest first. */
    private Set<String> ahead(String id) {
        Set<String> out = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>(List.of(id));
        while (!queue.isEmpty()) {
            String at = queue.poll();
            int i = graph.index(at);
            if (i < 0 || seen.contains(at) || !out.add(at)) continue;
            for (Port p : DialogueGraph.ports(graph.node(i))) queue.add(p.target());
        }
        return out;
    }

    /** Parts nobody comes to stand below: first those that at least begin something. */
    private void lost() {
        boolean told = false;
        for (boolean first : new boolean[] {true, false}) {
            for (int i = 0; i < graph.nodes().size(); i++) {
                String id = DialogueGraph.text(graph.node(i), "id");
                if (seen.contains(id) || first && led(id)) continue;
                if (!told) rows.add(new Row(Kind.LOST, i, null, 0, 0, null, ""));
                told = true;
                walk(id, Set.of(), 0, null);
            }
        }
    }

    private boolean led(String id) {
        for (int i = 0; i < graph.nodes().size(); i++)
            for (Port p : DialogueGraph.ports(graph.node(i))) if (p.target().equals(id)) return true;
        return false;
    }
}
