package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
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
    void duplicateCopiesOneNodeWithNewIdAndKeepsLinks() {
        DocTree tree = newDialogue();
        JsonArray nodes = tree.doc.getAsJsonArray("nodes");
        int before = nodes.size();
        JsonObject first = nodes.get(0).getAsJsonObject();
        String id = first.get("id").getAsString();
        String next = first.get("next").getAsString();
        String text = first.get("text").getAsString();
        tree.collapsed.add("nodes[1]");

        DocTree.Row row = tree.rows().stream()
                .filter(r -> r.path().equals("nodes[0]"))
                .findFirst()
                .orElseThrow();
        assertEquals("nodes[1]", tree.duplicate(row));
        assertEquals(before + 1, nodes.size());
        JsonObject copy = nodes.get(1).getAsJsonObject();
        assertEquals(id + "_2", copy.get("id").getAsString());
        assertEquals(next, copy.get("next").getAsString());
        assertNotEquals(text, copy.get("text").getAsString());
        assertEquals(tree.text.get(text), tree.text.get(copy.get("text").getAsString()));
        assertTrue(tree.collapsed.contains("nodes[2]"));
        assertTrue(!tree.collapsed.contains("nodes[1]"));
        assertEquals(
                "nodes[1]",
                tree.duplicate(tree.rows().stream()
                        .filter(r -> r.path().equals("nodes[0]"))
                        .findFirst()
                        .orElseThrow()));
        assertEquals(id + "_3", nodes.get(1).getAsJsonObject().get("id").getAsString());
        assertEquals(id + "_2", nodes.get(2).getAsJsonObject().get("id").getAsString());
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

    @Test
    void firstRealGoalTakesThePlaceOfTheSample() {
        DocTree tree = Templates.fresh("quest", "demo:wood");
        JsonObject goal = com.google.gson.JsonParser.parseString("{\"id\":\"go\",\"kind\":\"reach\"}").getAsJsonObject();
        assertEquals(0, tree.add(Form.row(tree, "objectives"), goal.deepCopy()));
        assertEquals(1, tree.add(Form.row(tree, "objectives"), goal.deepCopy()));
        DocTree changed = Templates.fresh("quest", "demo:wood");
        changed.doc.getAsJsonArray("objectives").get(0).getAsJsonObject().addProperty("count", 7);
        assertEquals(1, changed.add(Form.row(changed, "objectives"), goal));
    }
}
