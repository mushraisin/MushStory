package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** A talk as a page (D150): the order of its rows, and what writing on it does to the document. */
class TalkPageTest {
    private static final String TALK = """
            {"entry": "a", "nodes": [
              {"id": "a", "type": "line", "speaker": "demo:kai", "to": "demo:noor", "text": "mce.story.demo.a", "next": "ask"},
              {"id": "ask", "type": "choice", "options": [
                {"text": "mce.story.demo.b", "next": "yes"}, {"text": "mce.story.demo.c", "next": "wait"},
                {"text": "mce.story.demo.e", "next": "a"}]},
              {"id": "yes", "type": "line", "text": "mce.story.demo.d", "next": "wait"},
              {"id": "wait", "type": "until", "when": {"fn": "has_item", "item": "minecraft:lantern"},
               "says": ["mce.story.demo.s"], "timeout": 200, "timeoutNext": "late", "next": "end"},
              {"id": "late", "type": "line", "text": "mce.story.demo.l", "next": "end"},
              {"id": "end", "type": "end"},
              {"id": "alone", "type": "wait", "ticks": 5, "next": "end"}]}""";
    private static final Map<String, String> NAMES =
            Map.of("player", "Гравець", "demo:kai", "Кай", "demo:noor", "Нур", "demo:zuri", "Зурі");

    private final DocTree tree =
            new DocTree("dialogue", "demo:a", JsonParser.parseString(TALK).getAsJsonObject());
    private final DialogueGraph graph = new DialogueGraph(tree);
    private final TalkWrite write = new TalkWrite(
            tree,
            graph,
            what -> what.equals("npc")
                    ? NAMES.entrySet().stream()
                            .filter(e -> e.getKey().contains(":"))
                            .map(e -> new Suggest.Option(e.getKey(), e.getValue()))
                            .toList()
                    : List.of(),
            NAMES::get);

    private String page() {
        return TalkPage.of(graph).stream()
                .map(r -> "  ".repeat(r.depth())
                        + switch (r.kind()) {
                            case PART -> id(r.node());
                            case REMINDER -> "says";
                            case OTHER -> "or";
                            case WAY -> "- " + r.way().target();
                            case GOTO -> "-> " + id(r.node());
                            case LOST -> "?";
                        })
                .collect(Collectors.joining("\n"));
    }

    private String id(int i) {
        return DialogueGraph.text(graph.node(i), "id");
    }

    private TalkPage.Row row(String id) {
        return TalkPage.of(graph).stream()
                .filter(r -> r.kind() == TalkPage.Kind.PART && id(r.node()).equals(id))
                .findFirst()
                .orElseThrow();
    }

    private void valid() {
        DialogueDef.CODEC.parse(JsonOps.INSTANCE, tree.doc.deepCopy()).getOrThrow();
    }

    private static Piece piece(String name) {
        return NodePieces.ALL.stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void waysStandFurtherInAndMeetAgain() {
        assertEquals("""
                a
                ask
                - yes
                  yes
                - wait
                - a
                  -> a
                wait
                says
                - late
                  late
                end
                ?
                alone
                -> end""", page());
    }

    @Test
    void whatIsPutInStandsRightThere() {
        int i = write.insert(piece("line"), row("a"));
        assertEquals("demo:noor", DialogueGraph.text(graph.node(i), "speaker")); // the one who was spoken to answers
        assertEquals("demo:kai", DialogueGraph.text(graph.node(i), "to"));
        assertEquals("ask", DialogueGraph.text(graph.node(i), "next"));
        int after = write.insert(piece("act"), row("ask")); // below all the answers, before what comes next
        assertEquals("wait", DialogueGraph.text(graph.node(after), "next"));
        String act = id(after);
        assertEquals(act, DialogueGraph.text(graph.node(graph.index("yes")), "next"));
        int first = write.insert(piece("wait"), null);
        assertEquals(id(first), graph.entry());
        assertTrue(page().startsWith(id(first) + "\na\n" + id(i) + "\nask"), page());
        assertFalse(tree.doc.has("editor")); // nothing was placed by hand, nothing is now
        valid();
    }

    @Test
    void aPartGoesToAnotherPlace() {
        assertTrue(write.move(graph.index("yes"), null));
        assertTrue(page().startsWith("yes\na\nask\n- wait\n- wait"), page());
        assertFalse(write.move(graph.index("ask"), null)); // several ways lead from it
        assertFalse(write.move(graph.index("yes"), row("yes")));
        assertTrue(write.move(graph.index("yes"), row("ask")));
        assertTrue(page().contains("  -> a\nyes\nwait"), page());
        valid();
    }

    @Test
    void remarksStayAtTheirWords() {
        JsonObject a = graph.node(0);
        String key = "mce.story.demo.a";
        write.write(a, key, "Де ти був весь цей час?");
        Piece pause = CuePieces.ALL.get(0);
        assertEquals(0, write.act(pause, graph.node(0), 3));
        assertEquals(0, write.act(pause, graph.node(0), 1));
        write.write(a, key, "Кажи, де ти був весь цей час?");
        assertEquals(List.of(2, 4), at(a));
        write.write(a, key, "Кажи, де ти був цей час?");
        assertEquals(List.of(2, 4), at(a));
        assertEquals(1, TalkWrite.shift(graph.node(0), 0, 6)); // to the very end
        assertEquals(List.of(4, 6), at(a));
        write.write(a, key, "Кажи, де ти був цей час? Га?");
        assertEquals(List.of(4, 6), at(a)); // written on after the pause
        write.drop(0, graph.node(0), 0);
        write.drop(0, graph.node(0), 0);
        assertFalse(a.has("acts"));
        valid();
    }

    /** Other words of a line stand below it, with remarks of their own; the last one takes the list with it. */
    @Test
    void otherWordsOfALine() {
        assertEquals(0, write.other(0));
        assertEquals(1, write.other(0));
        assertTrue(page().startsWith("a\nor\nor\nask"), page());
        JsonObject one = graph.node(0).getAsJsonArray("instead").get(0).getAsJsonObject();
        assertEquals(
                "demo:kai",
                one.getAsJsonObject("if")
                        .getAsJsonArray("args")
                        .get(0)
                        .getAsJsonObject()
                        .get("npc")
                        .getAsString());
        write.write(one, one.get("text").getAsString(), "Привіт, друже.");
        write.act(CuePieces.ALL.get(0), one, 1);
        assertEquals(List.of(1), at(one));
        assertFalse(graph.node(0).has("acts"));
        valid();
    }

    private static List<Integer> at(JsonObject line) {
        JsonArray all = line.getAsJsonArray("acts");
        return all.asList().stream()
                .map(e -> e.getAsJsonObject().has("at") ? e.getAsJsonObject().get("at").getAsInt() : 0)
                .toList();
    }

    @Test
    void aWrittenSceneBecomesLines() {
        int last = write.paste("""
                Кай: Нарешті. (пауза 1.5) Сідай.

                Гравець: Дякую.
                зурі: Час: вже пізно""", row("a"));
        assertEquals("demo:zuri", DialogueGraph.text(graph.node(last), "speaker"));
        assertEquals("Час: вже пізно", tree.text.get(DialogueGraph.text(graph.node(last), "text")));
        assertEquals("ask", DialogueGraph.text(graph.node(last), "next"));
        JsonObject first = graph.node(last - 2);
        assertEquals("Нарешті. Сідай.", tree.text.get(DialogueGraph.text(first, "text")));
        assertEquals(List.of(1), at(first));
        assertEquals(1.5, first.getAsJsonArray("acts").get(0).getAsJsonObject().get("seconds").getAsDouble());
        assertEquals("player", DialogueGraph.text(graph.node(last - 1), "speaker"));
        valid();
        var line = DialogueDef.CODEC
                .parse(JsonOps.INSTANCE, tree.doc.deepCopy())
                .getOrThrow()
                .nodes()
                .get(last - 1);
        assertEquals(DialogueNode.HERO, ((DialogueNode.Line) line).speaker().orElseThrow());
    }

    @Test
    void theCaretKnowsItsWord() {
        TalkInk ink = new TalkInk("one two  three", 4);
        assertEquals(1, ink.word());
        ink.go(1, true, false);
        assertEquals(9, ink.caret);
        ink.erase(-1, true);
        assertEquals("one three", ink.text);
        ink.go(1, true, true);
        assertEquals("three", ink.marked());
        ink.type("a\nb");
        assertEquals("one a b", ink.text);
    }
}
