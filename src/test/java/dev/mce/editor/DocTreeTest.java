package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class DocTreeTest {
    private DocTree newDialogue() {
        DocTree tree = new DocTree("dialogue", "demo:talk", new JsonObject());
        Templates.document("dialogue", "demo", "talk", tree::newKey)
                .entrySet()
                .forEach(e -> tree.doc.add(e.getKey(), e.getValue()));
        return tree;
    }

    @Test
    void nodeAddedAfterSelectionTakesOverItsLink() {
        DocTree tree = newDialogue();
        var nodes = tree.doc.getAsJsonArray("nodes");
        int hello = 0;
        String oldNext = nodes.get(hello).getAsJsonObject().get("next").getAsString();
        int at = tree.addNode(
                Pieces.make(NodePieces.ALL.get(0), tree, w -> java.util.List.of(), nodes)
                        .getAsJsonObject(),
                "nodes[" + hello + "]");
        assertEquals(hello + 1, at);
        var fresh = tree.doc.getAsJsonArray("nodes").get(at).getAsJsonObject();
        assertEquals(
                fresh.get("id").getAsString(),
                tree.doc
                        .getAsJsonArray("nodes")
                        .get(hello)
                        .getAsJsonObject()
                        .get("next")
                        .getAsString());
        assertEquals(oldNext, fresh.get("next").getAsString());
    }

    @Test
    void newTextGoesToTheAuthorsLanguageAndEnglish() {
        DocTree tree = newDialogue();
        JsonObject payload = tree.textPayload("uk_ua");
        assertTrue(payload.getAsJsonObject("uk_ua").size() > 0);
        assertEquals(
                payload.getAsJsonObject("uk_ua").keySet(),
                payload.getAsJsonObject("en_us").keySet());
        tree.newKeys.forEach(k -> assertTrue(k.startsWith("mce.story.demo.talk."), k));
    }

    @Test
    void editingTextKeepsTheKey() {
        DocTree tree = newDialogue();
        DocTree.Row text = tree.rows().stream()
                .filter(r -> DocTree.isTextKey(r.value()))
                .findFirst()
                .orElseThrow();
        String key = text.value().getAsString();
        tree.set(text, "Changed");
        assertEquals("Changed", tree.text.get(key));
        assertTrue(tree.rows().stream()
                .anyMatch(r ->
                        r.value().isJsonPrimitive() && r.value().getAsString().equals(key)));
    }
}
