package dev.mce.client.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Manner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Feet stand on the ground: a loop goes as far as it says (D144). */
class StepsTest {
    private static AnimDef way(double stride) {
        return new AnimDef(20, true, false, 5, List.of(), List.of(), List.of(), stride, 0, Optional.empty());
    }

    private static AnimDef ready(String id) throws IOException {
        JsonObject o = JsonParser.parseString(
                        Files.readString(Path.of("src/main/resources/data/mce/mce/animations/" + id + ".json")))
                .getAsJsonObject();
        o.remove("schemaVersion"); // the loader takes it
        return AnimDef.CODEC.parse(JsonOps.INSTANCE, o).getOrThrow();
    }

    @Test
    void aLoopIsAsLongAsItsStride() {
        var ways = new Steps.Ways(way(2), way(3), way(5));
        assertEquals(1, ways.cycles(2, 0.1, 0), 1e-6);
        assertEquals(1, ways.cycles(3, 0.2, 1), 1e-6);
        assertEquals(1, ways.cycles(5, 0.28, 2), 1e-6);
        assertEquals(1, ways.cycles(4, 0.25, 1.5f), 1e-6, "between a brisk walk and a run the stride is between them");
        assertTrue(ways.cycles(2, 0.02, 0) > 1, "who hardly moves makes short steps");
    }

    /** D164: nobody runs a little while walking. */
    @Test
    void aPlayerWhoWalksDoesNotRun() {
        assertEquals(0, Steps.Ways.gear(0.1), 1e-6, "somebody in no hurry");
        assertEquals(1, Steps.Ways.gear(0.2), 1e-6, "a character of the usual speed");
        assertEquals(1, Steps.Ways.gear(0.2158), 1e-6, "a player who walks");
        assertEquals(2, Steps.Ways.gear(0.2806), 1e-6, "a player who sprints");
    }

    /** The foot that stands goes back under the body as fast as the body goes ahead: the legs are 0.7 blocks long. */
    @Test
    void readyWaysSayHowFarTheyGo() throws IOException {
        for (String id : List.of("walk", "walk_brisk", "walk_old", "limp", "jog", "run", "sprint", "sneak")) {
            AnimDef d = ready(id);
            assertTrue(d.loop(), id);
            assertTrue(d.stride() > 0.5 && d.stride() < 5, id + " " + d.stride());
        }
        assertTrue(ready("walk_old").stride() < ready("walk").stride());
        assertTrue(ready("walk").stride() < ready("run").stride());
    }

    @Test
    void whatThePlayerDoesByItselfIsWrittenAndRead() {
        Manner m = Manner.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{'walk':'mce:walk_calm','water':'mce:none'}"))
                .getOrThrow();
        assertTrue(m.on() && m.idle().isEmpty());
        assertEquals("mce:walk_calm", m.walk().orElseThrow().toString());
        assertEquals(2, m.all().count());
        assertEquals(
                m,
                Manner.CODEC
                        .parse(
                                JsonOps.INSTANCE,
                                Manner.CODEC.encodeStart(JsonOps.INSTANCE, m).getOrThrow())
                        .getOrThrow());
        assertFalse(Manner.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{'on':false}"))
                .getOrThrow()
                .on());
    }
}
