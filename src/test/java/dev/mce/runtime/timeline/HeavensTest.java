package dev.mce.runtime.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.SkyLook;
import org.junit.jupiter.api.Test;

/** The sky of a scene and the lands in it (D186). */
class HeavensTest {
    private static Heavens of(String tracks) {
        SceneDef def = SceneDef.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{\"duration\":200,\"tracks\":[" + tracks + "]}"))
                .getOrThrow();
        return new Heavens(def);
    }

    private static final String LAND =
            """
            {"type":"planet","target":"far","keys":[{"t":0,"near":0.2,"up":20,"turn":170,"ease":"linear"},
             {"t":100,"near":0.8,"up":40,"turn":190,"crack":1,"land":"burnt"},{"t":150,"hidden":true}]}""";

    @Test
    void aLandComesNearerEvenly() {
        Heavens h = of(LAND);
        Heavens.Ball a = h.balls(0).getFirst(), mid = h.balls(50).getFirst(), b = h.balls(100).getFirst();
        assertEquals(0.5, Heavens.near(mid.gap(), mid.size()), 1e-6);
        assertEquals(180, mid.turn(), 1e-6);
        assertTrue(a.wide() < mid.wide() && mid.wide() < b.wide());
        // every step nearer looks as much larger as the one before it
        assertEquals(mid.gap() / a.gap(), b.gap() / mid.gap(), 1e-6);
        assertEquals(Heavens.LAND, mid.land());
        assertEquals("burnt", b.land());
    }

    @Test
    void withoutEasingItNeverStopsAtAKeyAndNeverJerks() {
        Heavens h = of(
                """
                {"type":"planet","target":"far","keys":[{"t":0,"near":0.3},{"t":60,"near":0.4},{"t":80,"near":0.6},{"t":180,"near":0.8}]}""");
        double was = 0.3, fast = 0;
        for (int t = 1; t <= 180; t++) {
            Heavens.Ball b = h.balls(t).getFirst();
            double now = Heavens.near(b.gap(), b.size()), step = now - was;
            assertTrue(step >= -1e-9 && Math.abs(step - fast) < 0.0025, "at " + t + ": " + fast + " > " + step);
            if (t == 60 || t == 80) assertTrue(step > 0.001, "it stops at " + t);
            was = now;
            fast = step;
        }
        assertEquals(0.4, Heavens.near(h.balls(60).getFirst().gap(), Heavens.SIZE), 1e-6);
    }

    @Test
    void aHiddenLandIsStillKnownToTheEditor() {
        Heavens h = of(LAND);
        assertTrue(h.balls(160).isEmpty());
        assertEquals("burnt", h.ball("far", 160).orElseThrow().land());
        assertTrue(h.ball("nobody", 160).isEmpty());
    }

    @Test
    void theSkyGoesFromOneLookToTheNext() {
        Heavens h = of(
                """
                {"type":"sky","keys":[{"t":20,"look":"ash","haze":100,"ease":"linear"},{"t":60,"look":"blood","haze":400},{"t":100}]}""");
        assertTrue(h.air(10).isEmpty());
        assertEquals(SkyLook.ASH.low, h.air(20).orElseThrow().low());
        assertEquals(200, h.air(40).orElseThrow().haze(), 0.5);
        assertEquals(SkyLook.BLOOD.high, h.air(60).orElseThrow().high());
        // back to the sky of the world: the colours stay, there is only less and less of them
        Heavens.Air last = h.air(80).orElseThrow();
        assertEquals(SkyLook.BLOOD.high, last.high());
        assertEquals(0.5, last.much(), 0.01);
        assertTrue(h.air(100).isEmpty());
    }
}
