package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.data.model.Cue;
import dev.mce.editor.DialogueGraph.Port;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What is changed on the page of a talk (D150). The caller remembers the document before. */
final class TalkWrite {
    /** "Kai: Where were you?", "(pause 2)". */
    private static final Pattern WHO = Pattern.compile("^\\s*([^:.!?,\\n]{1,40}):\\s*(.*)$");

    /** One to three words, the first with a capital letter. */
    private static final Pattern NAME = Pattern.compile("\\p{Lu}[\\p{L}\\d'\u2019-]*(?: [\\p{L}\\d'\u2019-]+){0,2}");

    private static final Pattern PAUSE =
            Pattern.compile("\\(\\s*(?:pause|пауза)\\s*(\\d+(?:[.,]\\d+)?)?[^)]*\\)\\s*", Pattern.CASE_INSENSITIVE);

    private final DocTree tree;
    private final DialogueGraph graph;
    private final Suggest.Known known;
    /** What a character or the player is called. */
    private final Function<String, String> called;

    TalkWrite(DocTree tree, DialogueGraph graph, Suggest.Known known, Function<String, String> called) {
        this.tree = tree;
        this.graph = graph;
        this.known = known;
        this.called = called;
    }

    // --- parts ---

    /** Puts a new part in below a row; its number. */
    int insert(Piece piece, TalkPage.Row under) {
        TalkPage.Row below = under == TalkPage.TOP ? null : under;
        JsonObject node = Pieces.make(piece, tree, known, graph.nodes()).getAsJsonObject();
        String type = DialogueGraph.text(node, "type");
        if (type.equals("line")) speak(node, below);
        if (type.equals("act")) node.getAsJsonArray("acts").forEach(a -> actor(a.getAsJsonObject(), below));
        boolean placed = graph.placed();
        int i = graph.add(node, 0, 0);
        if (!placed) graph.forgetPlaces();
        else graph.room(DialogueGraph.text(node, "id"), below == null ? "" : id(below.node()));
        hang(i, below);
        return i;
    }

    private String id(int node) {
        return DialogueGraph.text(graph.node(node), "id");
    }

    /** Ties a part in below a row, or before everything. */
    private void hang(int i, TalkPage.Row below) {
        String id = id(i);
        int entry = graph.index(graph.entry());
        if (below == null && entry >= 0 && DialogueGraph.text(graph.node(entry), "type").equals("start")) below = row(entry);
        String then = below == null
                ? graph.entry()
                : below.after() != null ? below.after().target() : below.before();
        if (graph.index(then) >= 0)
            for (Port p : DialogueGraph.ports(graph.node(i)))
                if (p.kind() != Port.Kind.TIMEOUT) graph.connect(p, then);
        if (below == null) tree.doc.addProperty("entry", id);
        else if (below.after() != null) graph.connect(below.after(), id);
        else
            for (int n = 0; n < graph.nodes().size(); n++)
                for (Port p : DialogueGraph.ports(graph.node(n)))
                    if (n != i && p.target().equals(then)) graph.connect(p, id);
    }

    /** Takes a part to another place of the page; false when it cannot go there. */
    boolean move(int i, TalkPage.Row below) {
        if (below == TalkPage.TOP) below = null;
        JsonObject n = graph.node(i);
        List<Port> ports = DialogueGraph.ports(n);
        if (ports.isEmpty() || ports.get(0).kind() != Port.Kind.NEXT || below != null && !below.open()) return false;
        if (below != null && below.node() == i) return false; // where it is
        String id = id(i), next = ports.get(0).target();
        if (below != null && below.after() != null && below.after().target().equals(id)) return false;
        for (int k = 0; k < graph.nodes().size(); k++)
            for (Port p : DialogueGraph.ports(graph.node(k))) if (p.target().equals(id)) graph.connect(p, next);
        if (graph.entry().equals(id)) tree.doc.addProperty("entry", next);
        if (below != null && below.after() == null && below.before().equals(id))
            below = new TalkPage.Row(below.kind(), below.node(), null, 0, 0, null, next);
        hang(i, below);
        return true;
    }

    /** Who says a new line: the one who was spoken to, else whoever spoke. */
    private void speak(JsonObject line, TalkPage.Row below) {
        JsonObject last = said(below);
        String who = last == null ? "" : DialogueGraph.text(last, "speaker");
        String to = last == null ? "" : DialogueGraph.text(last, "to");
        boolean turns = to.contains(":");
        if (who.isEmpty() && last == null) who = Cast.of(tree.doc).stream().findFirst().orElse("");
        set(line, "speaker", turns ? to : who);
        if (!to.isEmpty()) set(line, "to", turns ? who : to);
    }

    /** The line that is said before this place. */
    private JsonObject said(TalkPage.Row below) {
        if (below == null) return null;
        List<TalkPage.Row> rows = TalkPage.of(graph);
        JsonObject last = null;
        for (TalkPage.Row r : rows) {
            JsonObject n = graph.node(r.node());
            if (r.kind() == TalkPage.Kind.PART && DialogueGraph.text(n, "type").equals("line")) last = n;
            if (r.kind() == below.kind() && r.node() == below.node() && r.item() == below.item()) return last;
        }
        return last;
    }

    private void actor(JsonObject cue, TalkPage.Row below) {
        JsonObject last = said(below);
        String who = last == null ? "" : DialogueGraph.text(last, "speaker");
        if (who.isEmpty()) who = Cast.of(tree.doc).stream().findFirst().orElse("");
        if (CuePieces.fits(cue, "who") && !who.isEmpty()) cue.addProperty("who", who);
    }

    /** The line may be said in other words: at first when the one who speaks is a friend. Which of them it is. */
    int other(int node) {
        JsonObject line = graph.node(node);
        if (!line.has("instead")) line.add("instead", new JsonArray());
        JsonArray all = line.getAsJsonArray("instead");
        JsonObject one = Pieces.make(NodePieces.OTHER, tree, known, all).getAsJsonObject();
        String who = DialogueGraph.text(line, "speaker");
        if (who.contains(":"))
            one.getAsJsonObject("if")
                    .getAsJsonArray("args")
                    .get(0)
                    .getAsJsonObject()
                    .addProperty("npc", who);
        all.add(one);
        return all.size() - 1;
    }

    static void set(JsonObject o, String key, String value) {
        if (value.isEmpty()) o.remove(key);
        else o.addProperty(key, value);
    }

    // --- what is done ---

    /** One more thing that happens before a word, or in a part without words; its number. */
    int act(Piece piece, JsonObject n, int word) {
        boolean line = n.has("text");
        if (!n.has("acts")) n.add("acts", new JsonArray());
        JsonArray all = n.getAsJsonArray("acts");
        JsonObject cue = Pieces.make(piece, tree, known, all).getAsJsonObject();
        if (line && word > 0) cue.addProperty("at", word);
        if (!line && CuePieces.fits(cue, "who")) {
            String who = "";
            for (JsonElement e : all)
                if (e.getAsJsonObject().has("who")) who = DialogueGraph.text(e.getAsJsonObject(), "who");
            if (who.isEmpty()) who = Cast.of(tree.doc).stream().findFirst().orElse("");
            set(cue, "who", who);
        }
        return put(all, cue, line);
    }

    private static int at(JsonObject cue) {
        return cue.has("at") ? cue.get("at").getAsInt() : 0;
    }

    /** Behind everything that happens at the same word or earlier. */
    private static int put(JsonArray all, JsonObject cue, boolean line) {
        int i = all.size();
        if (line) while (i > 0 && at(all.get(i - 1).getAsJsonObject()) > at(cue)) i--;
        all.add(cue);
        for (int k = all.size() - 1; k > i; k--) all.set(k, all.get(k - 1));
        all.set(i, cue);
        return i;
    }

    /** Takes something that happens to another word; its new number. */
    static int shift(JsonObject n, int act, int word) {
        JsonArray all = n.getAsJsonArray("acts");
        JsonObject cue = all.remove(act).getAsJsonObject();
        if (word > 0) cue.addProperty("at", word);
        else cue.remove("at");
        return put(all, cue, true);
    }

    void drop(int node, JsonObject n, int act) {
        n.getAsJsonArray("acts").remove(act);
        if (!n.getAsJsonArray("acts").isEmpty()) return;
        if (DialogueGraph.text(n, "type").equals("act")) graph.remove(node);
        else n.remove("acts");
    }

    // --- words ---

    String words(String key) {
        String s = tree.text.getOrDefault(key, "");
        return s.equals("...") ? "" : s;
    }

    /** A line without a word in which nothing happens. */
    boolean blank(JsonObject node) {
        return DialogueGraph.text(node, "type").equals("line")
                && words(DialogueGraph.text(node, "text")).isBlank()
                && !node.has("acts")
                && !node.has("instead")
                && !node.has("voice")
                && !node.has("effects");
    }

    /** Other words of a line; what happens in it stays at the words it was put to. */
    void write(JsonObject node, String key, String now) {
        String was = words(key);
        tree.text.put(key, now);
        tree.changedText.add(key);
        tree.dirty = true;
        if (!DialogueGraph.text(node, "text").equals(key)) return;
        for (JsonElement e : DialogueGraph.list(node, "acts")) {
            JsonObject cue = e.getAsJsonObject();
            if (at(cue) > 0) cue.addProperty("at", TalkInk.moved(was, now, at(cue)));
        }
    }

    /** "Kai:" at the beginning says who speaks; the words without it. */
    String spoken(JsonObject line, String words) {
        Matcher m = WHO.matcher(words);
        if (!m.matches()) return words;
        String who = who(m.group(1));
        if (who == null) return words;
        String was = DialogueGraph.text(line, "speaker");
        set(line, "speaker", who);
        if (DialogueGraph.text(line, "to").equals(who)) set(line, "to", was); // nobody speaks to themselves
        return m.group(2);
    }

    /** Whose name this is, null for nobody's. */
    private String who(String name) {
        String s = name.strip();
        if (s.equalsIgnoreCase(called.apply(Cue.PLAYER))) return Cue.PLAYER;
        for (Suggest.Option o : known.of("npc"))
            if (s.equalsIgnoreCase(o.label()) || s.equalsIgnoreCase(o.value())) return o.value();
        for (String id : Cast.of(tree.doc)) if (s.equalsIgnoreCase(called.apply(id))) return id;
        return null;
    }

    /** A name a line begins with that nobody has yet, null when there is none. */
    String stranger() {
        for (JsonElement e : graph.nodes()) {
            JsonObject n = e.getAsJsonObject();
            if (!DialogueGraph.text(n, "type").equals("line")) continue;
            Matcher m = WHO.matcher(words(DialogueGraph.text(n, "text")));
            if (m.matches() && NAME.matcher(m.group(1).strip()).matches() && who(m.group(1)) == null) return m.group(1).strip();
        }
        return null;
    }

    /** Somebody has got that name: the lines that begin with it are theirs. */
    void named() {
        for (JsonElement e : graph.nodes()) {
            JsonObject n = e.getAsJsonObject();
            if (!DialogueGraph.text(n, "type").equals("line")) continue;
            String key = DialogueGraph.text(n, "text"), words = words(key), said = spoken(n, words);
            if (said.equals(words)) continue;
            tree.text.put(key, said);
            tree.changedText.add(key);
        }
    }

    /** Lines written somewhere else, one under another: each becomes a line of the talk. The last one. */
    int paste(String all, TalkPage.Row below) {
        int last = -1;
        Piece line = NodePieces.ALL.get(0);
        for (String s : all.split("\\R")) {
            if (s.isBlank()) continue;
            last = insert(line, last < 0 ? below : row(last));
            JsonObject n = graph.node(last);
            String words = spoken(n, s.strip()), key = DialogueGraph.text(n, "text");
            Matcher m = PAUSE.matcher(words);
            while (m.find()) {
                Piece wait = CuePieces.ALL.get(0);
                int i = act(wait, n, TalkInk.word(words, m.start()));
                if (m.group(1) != null)
                    n.getAsJsonArray("acts")
                            .get(i)
                            .getAsJsonObject()
                            .add("seconds", new JsonPrimitive(Double.parseDouble(m.group(1).replace(',', '.'))));
                words = words.substring(0, m.start()) + words.substring(m.end());
                m = PAUSE.matcher(words);
            }
            tree.text.put(key, words.strip());
            tree.changedText.add(key);
        }
        return last;
    }

    private TalkPage.Row row(int node) {
        return new TalkPage.Row(
                TalkPage.Kind.PART, node, null, 0, 0, DialogueGraph.ports(graph.node(node)).get(0), "");
    }
}
