package dev.mce.runtime.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SceneClockTest {
    private static SceneClock clock(String keys) {
        String json = "{'duration':100,'tracks':[{'type':'event','keys':[" + keys + "]}]}";
        SceneDef def = SceneDef.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json.replace('\'', '"')))
                .getOrThrow();
        SceneClock c = new SceneClock(new SceneTimeline(def, Map.of()));
        c.begin();
        return c;
    }

    private static List<SceneClock.Step> run(SceneClock c, int ticks) {
        List<SceneClock.Step> out = new ArrayList<>();
        for (int i = 0; i < ticks; i++) out.add(c.advance());
        return out;
    }

    private static long marks(List<SceneClock.Step> steps) {
        return steps.stream()
                .flatMap(s -> s.fired().stream())
                .filter(f -> f.key() instanceof TrackKey.Flash)
                .count();
    }

    @Test
    void withoutControlsATickIsATick() {
        SceneClock c = clock("{'t':5,'action':'flash','ticks':3}");
        assertEquals(1, marks(run(c, 5)));
        assertEquals(5, c.tick());
        run(c, 95);
        assertTrue(c.finished());
    }

    /** An author winds it: from its beginning to a moment, everything on the way happens once (D189). */
    @Test
    void windsToAMoment() {
        SceneClock c = clock("{'t':5,'action':'flash','ticks':3},{'t':30,'action':'flash','ticks':3},{'t':60,'action':'flash','ticks':3}");
        run(c, 70);
        c.restart();
        assertEquals(0, c.tick());
        assertEquals(2, c.forward(40).stream().filter(f -> f.key() instanceof TrackKey.Flash).count());
        assertEquals(40, c.tick());
        assertEquals(1, marks(run(c, 30)), "what comes after it comes as always");
        c.forward(500);
        assertTrue(c.finished(), "no further than its end");
    }

    @Test
    void choosingStopsTheSceneAndAKeyDecides() {
        SceneClock c = clock("{'t':10,'action':'control','keys':[{'key':'use','then':{'go':'a'}},{'key':'sneak'}]}");
        run(c, 60);
        assertEquals(10, c.time());
        assertEquals(0, c.active().getAsInt());
        assertEquals(-1, c.left());
        assertFalse(c.input(3, 0, true), "a late press of another control means nothing");
        assertTrue(c.input(0, 0, true));
        SceneClock.Ended e = c.advance().ended().orElseThrow();
        assertTrue(e.success());
        assertEquals("a", e.outcomes().get(0).go().orElseThrow());
        run(c, 10);
        assertTrue(c.time() > 14 && c.active().isEmpty());
    }

    @Test
    void timeRunsOut() {
        SceneClock c = clock("{'t':2,'action':'control','time':20,'keys':[{'key':'jump'}],'else':{'go':'fell'}}");
        run(c, 2);
        List<SceneClock.Step> steps = run(c, 20);
        SceneClock.Ended e = steps.get(19).ended().orElseThrow();
        assertFalse(e.success());
        assertEquals("fell", e.outcomes().get(0).go().orElseThrow());
    }

    @Test
    void holdingMovesThePieceOnAndBackAndFiresOnce() {
        SceneClock c = clock("{'t':10,'action':'control','mode':'hold','ticks':20,"
                + "'keys':[{'key':'forward'},{'key':'back','back':true}]},{'t':15,'action':'flash','ticks':2}");
        run(c, 30);
        assertEquals(10, c.time());
        c.input(0, 0, true);
        long marks = marks(run(c, 12));
        assertTrue(c.time() > 16 && c.time() < 22);
        c.input(0, 0, false);
        run(c, 12);
        double still = c.time();
        run(c, 5);
        assertEquals(still, c.time());
        c.input(0, 1, true);
        run(c, 60);
        assertEquals(10, c.time());
        c.input(0, 1, false);
        c.input(0, 0, true);
        List<SceneClock.Step> rest = run(c, 40);
        assertEquals(1, marks + marks(rest));
        assertTrue(rest.stream().anyMatch(s -> s.ended().isPresent()));
    }

    @Test
    void mashingTakesTheGivenPressesAndSlipsBack() {
        SceneClock c = clock("{'t':10,'action':'control','mode':'mash','ticks':20,'presses':4,'slip':0.5,"
                + "'keys':[{'key':'jump'}]}");
        run(c, 10);
        for (int i = 0; i < 2; i++) {
            c.input(0, 0, true);
            c.input(0, 0, false);
        }
        run(c, 6);
        assertTrue(c.time() > 15);
        run(c, 60);
        assertEquals(10, c.time());
        boolean over = false;
        for (int i = 0; i < 5 && !over; i++) {
            c.input(0, 0, true);
            over = run(c, 7).stream().anyMatch(s -> s.ended().isPresent());
        }
        assertTrue(over);
    }

    @Test
    void jumpsLandOnTheirKeysAndControls() {
        SceneClock c = clock("{'t':40,'action':'checkpoint','name':'a'},{'t':40,'action':'flash','ticks':2},"
                + "{'t':40,'action':'control','keys':[{'key':'use'}]}");
        run(c, 3);
        assertEquals(
                2,
                c.jump(40).stream()
                        .filter(f -> !(f.key() instanceof TrackKey.Control))
                        .count());
        assertEquals(40, c.time());
        assertTrue(c.active().isPresent());
    }

    @Test
    void skippingStopsAtTheNextControl() {
        SceneClock c = clock("{'t':30,'action':'control','keys':[{'key':'use'}]}");
        c.fastForward();
        assertEquals(30, c.time());
        c.input(0, 0, true);
        c.advance();
        c.fastForward();
        assertTrue(c.finished());
    }

    @Test
    void slowMotionTakesLonger() {
        SceneClock c = clock("{'t':10,'action':'speed','speed':0.25,'ticks':10,'blend':0}");
        run(c, 20);
        assertTrue(c.time() < 16, "at " + c.time());
        run(c, 130);
        assertTrue(c.finished());
    }
}
