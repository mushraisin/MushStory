package dev.mce.editor;

import dev.mce.editor.DialogueGraph.Port;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which parts of a talk come one after another when one of them is looked at (D185). */
final class Route {
    /** So many parts after the picked one. */
    private static final int AHEAD = 80;

    private Route() {}

    /** From the beginning by the shortest way to a part, then on by the first way of each. */
    static List<Integer> of(DialogueGraph graph, int picked, Port first) {
        Map<Integer, Integer> from = new HashMap<>();
        Deque<Integer> queue = new ArrayDeque<>();
        int entry = graph.index(graph.entry());
        if (entry >= 0) queue.add(entry);
        from.put(entry, -1);
        while (!queue.isEmpty() && !from.containsKey(picked)) {
            int at = queue.poll();
            for (Port p : DialogueGraph.ports(graph.node(at))) {
                int to = graph.index(p.target());
                if (to >= 0 && from.putIfAbsent(to, at) == null) queue.add(to);
            }
        }
        List<Integer> out = new ArrayList<>();
        if (picked >= 0 && from.containsKey(picked)) for (int i = picked; i >= 0; i = from.get(i)) out.add(0, i);
        else if (picked >= 0) out.add(picked); // nothing leads there
        else if (entry >= 0) out.add(entry);
        Set<Integer> seen = new HashSet<>(out);
        for (int n = 0; n < AHEAD && !out.isEmpty(); n++) {
            List<Port> ports = DialogueGraph.ports(graph.node(out.get(out.size() - 1)));
            if (ports.isEmpty()) break;
            int next = graph.index((n == 0 && first != null ? first : ports.get(0)).target());
            if (next < 0 || !seen.add(next)) break;
            out.add(next);
        }
        return out;
    }
}
