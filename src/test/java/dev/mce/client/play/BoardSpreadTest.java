package dev.mce.client.play;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BoardSpreadTest {
    private static final double WIDE = 1.1, HIGH = 1.24;

    @Test
    void everyClueIsOnItsWall() throws Exception {
        for (String name : List.of("cabin", "candles", "rain")) {
            BoardSpread wall = wall(name);
            for (int n = 0; n <= 16; n++) {
                List<double[]> at = wall.at(n, WIDE, new Random(n));
                assertEquals(n, at.size());
                for (double[] c : at) {
                    assertTrue(c[0] - WIDE / 2 >= wall.from() - 0.3 && c[0] + WIDE / 2 <= wall.to() + 0.3, name + " " + n + ": " + c[0]);
                    assertTrue(c[1] >= wall.low() + 0.35 && c[1] <= wall.top() - 0.35, name + " " + n + ": " + c[1]);
                }
            }
        }
    }

    @Test
    void aFewCluesDoNotCoverEachOther() throws Exception {
        for (String name : List.of("cabin", "candles", "rain")) {
            BoardSpread wall = wall(name);
            for (int n = 1; n <= 12; n++)
                for (long seed = 0; seed < 20; seed++) {
                    List<double[]> at = wall.at(n, WIDE, new Random(seed));
                    for (double[] a : at)
                        for (double[] b : at)
                            assertTrue(
                                    a == b || Math.abs(a[0] - b[0]) >= WIDE - 0.01 || Math.abs(a[1] - b[1]) >= HIGH - 0.1,
                                    name + " " + n + " " + seed);
                }
        }
    }

    private static BoardSpread wall(String name) throws Exception {
        try (var in = BoardSpreadTest.class.getResourceAsStream("/assets/mce/stands/board_" + name + ".json")) {
            assertNotNull(in, name);
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return new BoardSpread(
                    o.get("from").getAsDouble(),
                    o.get("to").getAsDouble(),
                    o.get("low").getAsDouble(),
                    o.get("top").getAsDouble());
        }
    }
}
