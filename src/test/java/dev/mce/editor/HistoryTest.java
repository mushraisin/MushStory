package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class HistoryTest {
    private final DocTree tree = new DocTree(
            "npc",
            "demo:a",
            JsonParser.parseString("{\"name\":\"k.name\",\"n\":1}").getAsJsonObject());

    private DocTree.Row row(String path) {
        return tree.rows().stream()
                .filter(r -> r.path().equals(path))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void everyChangeOfAFieldGoesBackAndForth() {
        JsonObject first = tree.doc.deepCopy();
        tree.set(row("n"), "2");
        tree.remove(row("n"));
        assertFalse(tree.doc.has("n"));
        assertTrue(tree.history.undo(tree));
        assertEquals(2, tree.doc.get("n").getAsInt());
        assertTrue(tree.history.undo(tree));
        assertEquals(first, tree.doc);
        assertFalse(tree.history.undo(tree));
        assertTrue(tree.history.redo(tree));
        assertEquals(2, tree.doc.get("n").getAsInt());
    }

    @Test
    void wordsGoBackToo() {
        tree.text.put("k.name", "Lyra");
        tree.history.remember(tree);
        tree.text.put("k.name", "Orest");
        assertTrue(tree.history.undo(tree));
        assertEquals("Lyra", tree.text.get("k.name"));
        assertTrue(tree.changedText.contains("k.name"), "the server must hear of it");
        tree.history.redo(tree);
        assertEquals("Orest", tree.text.get("k.name"));
    }

    @Test
    void rememberedTwiceIsOneStep() {
        tree.history.remember(tree);
        tree.set(row("n"), "5"); // remembers by itself
        assertTrue(tree.history.undo(tree));
        assertEquals(1, tree.doc.get("n").getAsInt());
        assertFalse(tree.history.undo(tree));
    }

    @Test
    void anEmptiedNumberStays() {
        tree.set(row("n"), " ");
        assertEquals(1, tree.doc.get("n").getAsInt());
        assertFalse(tree.dirty);
    }
}
