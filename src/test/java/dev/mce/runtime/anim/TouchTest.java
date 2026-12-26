package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Rest.Side;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** D164: how far a wall is from somebody who leans on it is measured from the pose. */
class TouchTest {
    static AnimDef ready(String id) throws IOException {
        JsonObject o = JsonParser.parseString(
                        Files.readString(Path.of("src/main/resources/data/mce/mce/animations/" + id + ".json")))
                .getAsJsonObject();
        o.remove("schemaVersion"); // the loader takes it
        return AnimDef.CODEC.parse(JsonOps.INSTANCE, o).getOrThrow();
    }

    private static void check(String id, Side side, double gap, double high) throws IOException {
        Touch t = Touch.of(ready(id)).orElseThrow();
        assertEquals(side, t.side(), id);
        assertEquals(gap, t.gap(), 0.8, id + ": " + t);
        assertEquals(high, t.high(), 2.5, id + ": " + t);
    }

    @Test
    void readyPosesSayWhereTheBlockIs() throws IOException {
        check("idle_lean", Side.BACK, 5.3, 22);
        check("wall_press", Side.BACK, 3.8, 23);
        check("sit_wall", Side.BACK, 6.4, 12);
        check("lean_table", Side.TABLE, 5, 16);
        check("work_table", Side.TABLE, 5, 16);
        check("search", Side.TABLE, 8.7, 14);
        check("push", Side.FRONT, 12.8, 11);
    }

    @Test
    void theOtherSideOfTheBodyLeansOnTheOtherSide() throws IOException {
        AnimDef door = ready("lean_door");
        Touch right = Touch.of(door).orElseThrow();
        Touch left = Touch.of(AnimVariants.of(door, AnimDef.Part.ALL, true, Optional.empty())).orElseThrow();
        assertEquals(Side.RIGHT, right.side());
        assertEquals(Side.LEFT, left.side());
        assertEquals(right.gap(), left.gap(), 0.05);
        assertTrue(right.gap() > 7 && right.gap() < 14, "a shoulder: " + right);
    }

    @Test
    void whatIsWrittenComesBeforeWhatIsMeasured() throws IOException {
        assertEquals(7, Touch.of(ready("work_hammer")).orElseThrow().gap());
        assertTrue(Touch.of(ready("walk")).isEmpty());
    }
}
