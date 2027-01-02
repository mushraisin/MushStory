package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.Cue;
import dev.mce.editor.TalkFlow.Laid;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** What is picked and written on the page of a talk, and what the author does with it (D150). */
final class TalkHand {
    private final DocTree tree;
    final DialogueGraph graph;
    private final EditorSession session;
    final TalkWrite write;
    final TalkFlow flow;
    private final SuggestBox box;
    private final TalkScreen on;

    TalkPage.Row picked;
    /** Which of what happens in the picked row, -1 for the row itself. */
    int act = -1;
    /** What is being written, null when nothing is. */
    TalkInk ink;
    private JsonObject sample; // the first step of a new piece of the game, till another one is chosen

    private boolean typing;

    TalkHand(TalkScreen on, DialogueGraph graph, EditorSession session, TalkWrite write, TalkFlow flow, SuggestBox box) {
        this.on = on;
        this.tree = on.tree;
        this.graph = graph;
        this.session = session;
        this.write = write;
        this.flow = flow;
        this.box = box;
    }

    /** The picked row where it stands now, null when nothing is picked. */
    Laid laid() {
        return picked == null ? null : flow.of(picked);
    }

    void pick(TalkPage.Row row, int act) {
        on.leave();
        picked = row;
        ink = null;
        typing = false;
        Laid l = row == null ? null : flow.of(row);
        if (l != null && l.said()) tree.collapsed.add(root(l) + ".acts"); // they are seen on the page
        int acts = l == null ? 0 : DialogueGraph.list(l.node(), "acts").size();
        this.act = act < acts ? act : -1;
        on.picked(l == null ? on.tree.doc.has("settings") ? "settings" : "-" : root(l), l != null && l.acts());
    }

    private String root(Laid l) {
        String at = "nodes[" + l.row().node() + "]";
        if (act >= 0) return at + ".acts[" + act + "]";
        if (l.other()) return at + ".instead[" + l.row().item() + "]";
        if (l.row().kind() != TalkPage.Kind.WAY) return at;
        for (String list : new String[] {"options", "cases"}) {
            var all = DialogueGraph.list(l.node(), list);
            for (int i = 0; i < all.size(); i++) if (all.get(i) == l.row().way().holder()) return at + "." + list + "[" + i + "]";
        }
        return at;
    }

    /** A test begins with the picked part. */
    String from() {
        if (picked == null) return "";
        String id = DialogueGraph.text(graph.node(picked.node()), "id");
        return id.equals(graph.entry()) ? "" : id;
    }

    /** The row of a part, after the page has changed. */
    TalkPage.Row row(int node) {
        on.layout();
        for (Laid l : flow.rows) if (l.row().kind() == TalkPage.Kind.PART && l.row().node() == node) return l.row();
        return null;
    }

    /** Shows where a part stands. */
    void come(int node) {
        TalkPage.Row to = row(node);
        pick(to, -1);
        if (to != null) on.see(flow.of(to));
    }

    /** Writes in a row; {@code at} -1 for its end. */
    void write(TalkPage.Row row, int at) {
        pick(row, -1);
        Laid l = row == null ? null : flow.of(row);
        if (l == null || l.key() == null) return;
        if (on.cards()) { // the words of a card are written beside it
            String path = on.words(l);
            if (path != null) on.ask(path);
            on.see(l);
            return;
        }
        String s = write.words(l.key());
        ink = new TalkInk(s, at < 0 ? s.length() : at);
        on.see(l);
    }

    /** The first line; in a new talk one writes over the sample at once. */
    void begin(boolean anew) {
        TalkPage.Row first = flow.rows.get(0).row();
        if (anew) write(first, -1);
        else pick(first, -1);
        if (ink != null) ink.mark = 0;
        JsonObject node = graph.node(first.node());
        if (!anew || !DialogueGraph.text(node, "type").equals("do")) return;
        sample = node.deepCopy(); // a piece of the game: what does the player do first?
        step();
    }

    // --- changes ---

    void change(Runnable does) {
        tree.history.remember(tree);
        does.run();
        typing = false;
        on.layout();
    }

    /** A new part of this kind below the picked row, ready to be written. */
    void add(String name) {
        Piece piece = NodePieces.ALL.stream()
                .filter(p -> p.name().equals(name))
                .findFirst()
                .orElseThrow();
        add(piece, picked);
    }

    /** Where nothing can follow it goes above: before the end of the talk. */
    TalkPage.Row open(TalkPage.Row below) {
        TalkPage.Row out = below;
        for (int i = flow.rows.size() - 1; out != null && !out.open() && i >= 0; i--)
            if (flow.rows.get(i).y() < flow.of(below).y() && flow.rows.get(i).row().open()) out = flow.rows.get(i).row();
        return out != null && out.open() ? out : null;
    }

    private void add(Piece piece, TalkPage.Row below) {
        int[] made = {-1};
        Laid was = below == null || below == TalkPage.TOP ? null : flow.of(below);
        String blank = was != null && (write.blank(was.node()) || was.node().equals(sample)) ? DialogueGraph.text(was.node(), "id") : null;
        change(() -> {
            made[0] = write.insert(piece, open(below));
            if (blank != null) { // what comes takes the place of a line nobody has written
                String id = DialogueGraph.text(graph.node(made[0]), "id");
                graph.remove(graph.index(blank));
                made[0] = graph.index(id);
            }
            if (piece.name().startsWith(AddGroups.DO) && AddGroups.waits(piece)) graph.node(made[0]).addProperty("wait", true);
        });
        TalkPage.Row row = row(made[0]);
        if (row == null) return;
        JsonObject n = graph.node(made[0]);
        if (n.has("options")) row = flow.rows.get(flow.rows.indexOf(flow.of(row)) + 1).row(); // the first answer
        write(row, -1);
        if (n.has("acts")) pick(row, 0);
        on.see(flow.of(row));
        String asks = AddGroups.asks(piece), at = "nodes[" + made[0] + "].";
        List<JsonElement> does = DialogueGraph.list(n, "do");
        JsonObject first = does.isEmpty() ? new JsonObject() : does.get(0).getAsJsonObject();
        if (asks != null && n.has(asks)) on.ask(at + asks);
        else if (asks != null && first.has(asks)) on.ask(at + "do[0]." + asks);
        else if (first.has("pos")) on.ask(at + "do[0].pos");
    }

    /** The cutscene or the quest of the picked row, a document of its own. */
    Suggest.Link opens() {
        if (picked == null || picked.node() < 0) return null;
        String type = DialogueGraph.text(graph.node(picked.node()), "type");
        if (!type.equals("scene") && !type.equals("quest")) return null;
        DocTree.Row r = Form.row(on.tree, "nodes[" + picked.node() + "]." + type);
        return r == null || r.value().getAsString().isEmpty() ? null : Suggest.link(on.tree, r);
    }

    void open() {
        on.open();
    }

    /** Something the player has to get through. */
    void step() {
        on.menu.open(AddGroups.steps(), p -> add(p, picked));
    }

    /** Everything that can come after a row. */
    void offer(TalkPage.Row below) {
        on.menu.open(AddGroups.talk(), p -> add(p, below));
    }

    void does(String act, java.util.function.Consumer<JsonObject> how) {
        does(act, false, how);
    }

    /**
     * Somebody does this at the word that is worked on, or after a part where nothing can be done.
     *
     * @param apart as a part of its own in any case
     */
    void does(String act, boolean apart, java.util.function.Consumer<JsonObject> how) {
        Piece p = CuePieces.ALL.stream().filter(x -> x.name().equals(act)).findFirst().orElseThrow();
        Laid l = laid();
        if (!apart && l != null && l.acts()) {
            deed(p, how);
            return;
        }
        add("act");
        l = laid();
        if (l == null || !l.acts()) return;
        JsonObject node = l.node(), first = DialogueGraph.list(node, "acts").get(0).getAsJsonObject();
        change(() -> {
            write.act(p, node, 0);
            node.getAsJsonArray("acts").remove(first); // the one it was made with
            how.accept(DialogueGraph.list(node, "acts").get(0).getAsJsonObject());
        });
        pick(picked, 0);
    }

    private void deed(Piece p, java.util.function.Consumer<JsonObject> how) {
        Laid l = flow.of(picked);
        if (l == null || !l.acts()) return;
        int at = ink != null ? ink.word() : act >= 0 && l.said() ? word(l, act) : 0;
        int[] made = {-1};
        change(() -> {
            made[0] = write.act(p, l.node(), at);
            how.accept(DialogueGraph.list(l.node(), "acts").get(made[0]).getAsJsonObject());
        });
        TalkInk was = ink;
        pick(picked, made[0]);
        if (p.name().equals("wait")) ink = was; // writing goes on right after a pause
    }

    /** The picked line gets other words for when something is so. */
    void other() {
        Laid l = laid();
        if (l == null || !l.said()) return;
        TalkPage.Row r = picked;
        int[] made = {0};
        change(() -> made[0] = write.other(r.node()));
        write(new TalkPage.Row(TalkPage.Kind.OTHER, r.node(), null, made[0], r.depth(), r.after(), ""), -1);
    }

    private static int word(Laid l, int act) {
        JsonObject cue = DialogueGraph.list(l.node(), "acts").get(act).getAsJsonObject();
        return cue.has("at") ? cue.get("at").getAsInt() : 0;
    }

    /** Takes away what is picked: something that happens, an answer, or the whole part. */
    void remove() {
        Laid l = flow.of(picked);
        if (l == null) return;
        int i = flow.rows.indexOf(l), node = picked.node();
        if (act >= 0) change(() -> write.drop(node, l.node(), act));
        else if (l.other()) change(() -> {
            var all = graph.node(node).getAsJsonArray("instead");
            all.remove(picked.item());
            if (all.isEmpty()) graph.node(node).remove("instead");
        });
        else if (picked.kind() == TalkPage.Kind.REMINDER) change(() -> l.node().getAsJsonArray("says").remove(picked.item()));
        else if (picked.kind() == TalkPage.Kind.WAY) {
            var list = l.node().getAsJsonArray(l.node().has("options") ? "options" : "cases");
            if (list == null || list.size() < 2) return;
            change(() -> list.remove(picked.way().holder()));
        } else if (picked.kind() == TalkPage.Kind.PART && graph.nodes().size() > 1) change(() -> graph.remove(node));
        pick(flow.rows.isEmpty() ? null : flow.rows.get(Math.clamp(act >= 0 ? i : i - 1, 0, flow.rows.size() - 1)).row(), -1);
    }

    /** The document has gone back or forth. */
    void again() {
        on.layout();
        pick(picked, act);
    }

    void typed(Runnable does) {
        if (!typing) tree.history.remember(tree); // all that is typed at once goes back at once
        typing = true;
        does.run();
        Laid l = flow.of(picked);
        if (l == null) return;
        if (l.line()) {
            int gap = ink.text.length() - ink.text.stripLeading().length(); // after "Kai:"
            if (gap > 0) ink = new TalkInk(ink.text.substring(gap), ink.caret - gap);
            String s = write.spoken(l.node(), ink.text);
            if (!s.equals(ink.text)) ink = new TalkInk(s, ink.caret - (ink.text.length() - s.length()));
        }
        write.write(l.node(), l.key(), ink.text);
        on.layout();
        on.see(flow.of(picked));
    }

    /** A name or a number, where the caret is. */
    void slot(String s) {
        if (ink != null) typed(() -> ink.type(s));
    }

    /** Enter: the next line, the next answer, or the first line of an answer. */
    void next() {
        Laid l = flow.of(picked);
        if (l == null) return;
        if (l.row().kind() == TalkPage.Kind.REMINDER) {
            change(() -> l.node().getAsJsonArray("says").add(tree.newKey("text", "...")));
            TalkPage.Row r = picked;
            write(new TalkPage.Row(r.kind(), r.node(), null, l.node().getAsJsonArray("says").size() - 1, r.depth(), r.after(), ""), -1);
        } else if (write.blank(l.node())) ink = null; // one empty line is enough
        else add(NodePieces.ALL.get(0), l.row());
    }

    /** Lines that were begun and never written go before the talk is saved. */
    void tidy() {
        new TalkTidy(this).run();
    }

    /** The next one of them speaks, or is spoken to. */
    void turn(boolean to) {
        Laid l = laid();
        if (l == null || !l.line()) return;
        List<String> all = new java.util.ArrayList<>(List.of(Cue.PLAYER));
        all.addAll(Cast.of(tree.doc));
        String now = DialogueGraph.text(l.node(), to ? "to" : "speaker");
        String next = all.get((all.indexOf(now) + 1) % all.size());
        change(() -> l.node().addProperty(to ? "to" : "speaker", next));
    }

    /** Somebody of the strip says or does what is picked, or is spoken to. */
    void cast(String who, double mx, double my, boolean to) {
        if (who.equals("+")) {
            box.near(mx, my + 8);
            List<Suggest.Option> all = new java.util.ArrayList<>(session.known.of("npc"));
            if (!Cast.of(tree.doc).contains(Cast.THEM)) all.add(0, new Suggest.Option(Cast.THEM, TalkWords.them()));
            box.open(all, o -> cast(o.value().equals(Cast.THEM) ? Cast.THEM : Newcomer.take(session, tree.ns, o.value()), mx, my, to));
            Newcomer.offer(box);
            return;
        }
        if (who.startsWith("+")) { // the name written in a line
            TalkPage.Row was = picked;
            Newcomer.make(session, tree.ns, who.substring(1));
            change(write::named);
            write(was, -1);
            return;
        }
        Laid l = picked == null ? null : flow.of(picked);
        if (l == null || !l.acts()) {
            if (!Cue.PLAYER.equals(who) && !Cast.of(tree.doc).contains(who)) change(() -> join(who));
            return;
        }
        change(() -> {
            if (act >= 0) {
                JsonObject cue = DialogueGraph.list(l.node(), "acts").get(act).getAsJsonObject();
                if (CuePieces.fits(cue, to ? "to" : "who")) cue.addProperty(to ? "to" : "who", who);
            } else if (l.line()) l.node().addProperty(to ? "to" : "speaker", who);
        });
    }

    /** Takes part, though nothing is said or done yet. */
    private void join(String who) {
        if (!tree.doc.has("participants")) tree.doc.add("participants", new JsonArray());
        tree.doc.getAsJsonArray("participants").add(who);
    }

    /** Several lines become lines of the talk, one is written where the caret is. */
    void paste(String s) {
        if (ink != null && !s.strip().contains("\n")) {
            typed(() -> ink.type(s));
            return;
        }
        int[] last = {-1};
        change(() -> last[0] = write.paste(s, open(picked)));
        if (last[0] >= 0) write(row(last[0]), -1);
    }

    /** At which word the next thing will happen. */
    String where(Laid l) {
        if (!l.said()) return I18n.get("mce.editor.talk.also");
        String s = write.words(l.key());
        int at = ink != null ? ink.word() : act >= 0 ? word(l, act) : 0;
        String[] words = s.strip().split("\\s+");
        return at >= words.length || s.isBlank() ? I18n.get("mce.editor.talk.after") : I18n.get("mce.editor.talk.at", words[at].replaceAll("[.,!?;:]+$", ""));
    }
}
