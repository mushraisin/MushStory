package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** A new part of a talk: hung on an arrow, or put in after the picked one so that nothing has to be tied by hand (D146). */
final class NodeAdds {
    private final DocTree tree;
    private final DialogueGraph graph;
    private final EditorSession session;
    /** The arrow it hangs on, and where it goes. */
    private DialogueGraph.Port from;

    private double x, y;
    private boolean after;

    NodeAdds(DocTree tree, DialogueGraph graph, EditorSession session) {
        this.tree = tree;
        this.graph = graph;
        this.session = session;
    }

    double x() {
        return x;
    }

    /** At a place, on an arrow if there is one. */
    void at(DialogueGraph.Port from, double x, double y) {
        this.from = from;
        this.x = x;
        this.y = y;
        after = false;
    }

    /**
     * After the picked one, false when it leads nowhere.
     *
     * @param inside the answer that is picked in it
     */
    boolean after(GraphView.Box picked, JsonObject inside) {
        var ports = picked == null ? List.<DialogueGraph.Port>of() : DialogueGraph.ports(picked.node());
        if (ports.isEmpty()) return false;
        at(
                ports.stream().filter(p -> p.holder() == inside).findFirst().orElse(ports.get(0)),
                picked.x() + DialogueGraph.COLUMN,
                picked.y() + 6);
        return after = true;
    }

    /** Different ways begin with a question: on what they depend. */
    void which(JsonObject node, SuggestBox box, Consumer<Runnable> change) {
        if (!node.has("cases")) return;
        JsonObject way = node.getAsJsonArray("cases").get(0).getAsJsonObject();
        box.which(Pieces.CONDITIONS, p -> {
            change.accept(() -> way.add("if", Pieces.make(p, tree, session.known, null)));
            if (SpotEdit.asks(way.get("if")))
                new SpotEdit(session, tree).where(way.getAsJsonObject("if"), () -> {});
        });
    }

    /** Puts it in; the number of the new one. */
    int add(Piece piece, Map<String, GraphView.Box> boxes) {
        boolean lined = after && !graph.placed();
        if (!lined) // the rest stays where it is, or makes room
            boxes.values()
                    .forEach(b -> graph.place(b.id(), b.x() + (after && b.x() >= x - 20 ? DialogueGraph.COLUMN : 0), b.y()));
        JsonObject node = Pieces.make(piece, tree, session.known, graph.nodes()).getAsJsonObject();
        String speaker = graph.speaker(), then = from == null ? "" : from.target();
        if (DialogueGraph.text(node, "type").equals("line") && !speaker.isEmpty()) node.addProperty("speaker", speaker);
        int i = graph.add(node, (int) x, (int) y - 6);
        if (from != null) {
            // put in between: the new node goes on to where the arrow went before
            if (graph.index(then) >= 0) DialogueGraph.ports(node).forEach(p -> graph.connect(p, then));
            graph.connect(from, DialogueGraph.text(node, "id"));
        }
        if (lined) graph.forgetPlaces();
        return i;
    }
}
