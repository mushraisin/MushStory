package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.DialogueDef;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DialogueGraphTest {
    private static final String TALK = """
            {"entry": "hello", "nodes": [
              {"id": "hello", "type": "line", "text": "mce.story.demo.a", "next": "ask"},
              {"id": "ask", "type": "choice", "options": [
                {"text": "mce.story.demo.b", "next": "yes"}, {"text": "mce.story.demo.c", "next": "end"}]},
              {"id": "yes", "type": "line", "text": "mce.story.demo.d", "next": "end"},
              {"id": "end", "type": "end"},
              {"id": "alone", "type": "wait", "ticks": 5, "next": "end"}]}""";

    private final DocTree tree =
            new DocTree("dialogue", "demo:a", JsonParser.parseString(TALK).getAsJsonObject());
    private final DialogueGraph graph = new DialogueGraph(tree);

    private void valid() {
        JsonObject doc = tree.doc.deepCopy();
        DialogueDef.CODEC.parse(JsonOps.INSTANCE, doc).getOrThrow();
    }

    @Test
    void columnsFollowTheTalkAndNothingOverlaps() {
        Map<String, int[]> at = graph.layout(n -> 40);
        assertEquals(0, at.get("hello")[0]);
        assertTrue(at.get("ask")[0] > at.get("hello")[0]);
        assertEquals(at.get("yes")[0], at.get("end")[0]);
        assertTrue(Math.abs(at.get("yes")[1] - at.get("end")[1]) >= 40);
        assertTrue(at.get("alone")[1] > at.get("end")[1] + 40);
        assertEquals(Set.of("hello", "ask", "yes", "end"), graph.reached());
    }

    @Test
    void aMovedBoxStaysThereInTheSavedDocument() {
        graph.place("yes", 500, -30);
        valid();
        assertArrayEquals(new int[] {500, -30}, graph.layout(n -> 40).get("yes"));
        graph.forgetPlaces();
        assertFalse(tree.doc.has("editor"));
    }

    @Test
    void addingPullingAndRemovingKeepsTheTalkWhole() {
        JsonObject wait = JsonParser.parseString("{'id':'w','type':'wait','ticks':20,'next':'nowhere'}")
                .getAsJsonObject();
        int i = graph.add(wait, 10, 10);
        assertEquals("end", graph.node(i).get("next").getAsString());
        List<DialogueGraph.Port> options = DialogueGraph.ports(graph.node(1));
        graph.connect(options.get(1), "w");
        valid();
        graph.remove(graph.index("ask"));
        assertEquals("yes", graph.node(0).get("next").getAsString(), "goes on where the first option led");
        graph.remove(0);
        assertEquals("yes", graph.entry());
        valid();
    }
}
