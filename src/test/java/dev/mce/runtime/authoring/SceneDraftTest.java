package dev.mce.runtime.authoring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import dev.mce.runtime.timeline.AnchorFrame;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.Test;

class SceneDraftTest {
    private static SceneDraft draft() {
        return new SceneDraft(
                ResourceLocation.parse("t:s"),
                "a",
                new AnchorFrame(10, 64, 10, 90),
                GameType.CREATIVE,
                new JsonObject());
    }

    @Test
    void cameraKeysAreStoredInAnchorSpace() {
        SceneDraft d = draft();
        // anchor faces yaw 90 (west, -X): a point 2 blocks west is 2 forward
        d.addCamera(0, 8, 65, 10, 5, 90, false, 70);
        JsonObject k = d.keys("camera").get(0).getAsJsonObject();
        assertEquals("[2.0,1.0,0.0]", k.get("pos").toString());
        assertEquals("[5.0,0.0,0.0]", k.get("rot").toString());
        assertFalse(k.has("fov"), "default fov is omitted");
    }

    @Test
    void undoRedoKeepsAHundredSteps() {
        SceneDraft d = draft();
        for (int i = 0; i < 150; i++) {
            d.checkpoint();
            d.addCamera(i * 10, 10, 64, 10, 0, 0, false, 70);
        }
        int undone = 0;
        while (d.undo()) undone++;
        assertEquals(SceneDraft.HISTORY, undone);
        assertEquals(50, d.count("camera"));
        assertTrue(d.redo());
        assertEquals(51, d.count("camera"));
    }

    @Test
    void subtitlesGetKeysAndStretchTheDuration() {
        SceneDraft d = draft();
        d.addSubtitle(0, d.nextTextKey(), "Hi", 100, null);
        assertEquals("mce.story.t.s.2", d.nextTextKey());
        assertEquals(100, d.json.get("duration").getAsInt());
        assertTrue(d.removeLast());
        assertEquals(20, d.json.get("duration").getAsInt());
        assertEquals(0, d.json.getAsJsonArray("tracks").size(), "empty tracks are dropped");
    }
}
