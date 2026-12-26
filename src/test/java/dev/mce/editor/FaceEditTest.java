package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.editor.FaceEdit.Part;
import java.util.List;
import org.junit.jupiter.api.Test;

class FaceEditTest {
    private static DocTree npc() {
        return new DocTree(
                "npc",
                "demo:hero",
                JsonParser.parseString("{\"model\": {\"kind\": \"player\"}}").getAsJsonObject());
    }

    @Test
    void switchesLeaveNothingBehind() {
        DocTree tree = npc();
        FaceEdit edit = new FaceEdit(tree);
        edit.turn(Part.MOUTH);
        assertFalse(edit.on(Part.MOUTH));
        assertTrue(edit.on(Part.EYES));
        edit.turn(Part.MOUTH);
        assertTrue(edit.on(Part.MOUTH));
        assertFalse(tree.doc.getAsJsonObject("model").has("face"));
    }

    @Test
    void eyesAndMouthAreSwitchedEachForItself() {
        DocTree tree = npc();
        FaceEdit edit = new FaceEdit(tree);
        edit.turn(false, Part.EYES, Part.BROWS);
        assertFalse(edit.on(Part.EYES) || edit.on(Part.BROWS));
        assertTrue(edit.on(Part.MOUTH));
        edit.turn(false, Part.MOUTH);
        edit.turn(true, Part.EYES, Part.BROWS);
        assertTrue(edit.on(Part.EYES) && edit.on(Part.BROWS));
        assertFalse(edit.on(Part.MOUTH));
        edit.turn(true, Part.MOUTH);
        assertFalse(tree.doc.getAsJsonObject("model").has("face"));
    }

    @Test
    void marksAreKeptAndTakenBack() {
        DocTree tree = npc();
        FaceEdit edit = new FaceEdit(tree);
        List<Box> eyes = List.of(new Box(0.5f, 3, 2, 2), new Box(5.5f, 3, 2, 2));
        edit.mark(Part.EYES, eyes);
        assertEquals(eyes, edit.face().marks().eyes().orElseThrow());
        edit.mark(Part.MOUTH, List.of());
        assertTrue(edit.face().marks().mouth().orElseThrow().isEmpty(), "there is no mouth");
        edit.mark(Part.MOUTH, null);
        edit.mark(Part.EYES, null);
        assertFalse(tree.doc.getAsJsonObject("model").has("face"));
        assertTrue(tree.history.undo(tree));
        assertEquals(eyes, edit.face().marks().eyes().orElseThrow());
    }

    @Test
    void aBoxTakesThePlaceOfTheOneOnItsSide() {
        Box left = new Box(1, 4, 2, 1), right = left.mirrored(), higher = new Box(1, 3, 2, 2);
        List<Box> now = List.of(left, right);
        assertEquals(List.of(higher, higher.mirrored()), FaceEdit.placed(Part.EYES, now, higher, true));
        assertEquals(List.of(higher, right), FaceEdit.placed(Part.EYES, now, higher, false));
        Box middle = new Box(2, 3, 4, 2);
        assertEquals(List.of(middle), FaceEdit.placed(Part.EYES, now, middle, true), "one large eye");
        assertEquals(List.of(left), FaceEdit.placed(Part.MOUTH, List.of(middle), left, true));
    }
}
