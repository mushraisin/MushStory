package dev.mce.runtime.timeline;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.TestPacks;
import dev.mce.data.model.Easing;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class SceneTimelineTest {
    private static final double EPS = 1e-6;

    private static SceneTimeline parse(String json) {
        var obj = JsonParser.parseString(json).getAsJsonObject();
        obj.remove("schemaVersion"); // the loader strips it before the codec
        SceneDef def = SceneDef.CODEC.parse(JsonOps.INSTANCE, obj).getOrThrow();
        return new SceneTimeline(def, Map.of("snap", List.of(0.0, 1.0, 0.0, 1.0)));
    }

    private static final SceneTimeline PAN = parse("""
            { "schemaVersion": 1, "duration": 100, "tracks": [
              { "type": "camera", "keys": [
                { "t": 0, "shot": "a", "pos": [0, 2, 0], "rot": [0, 0, 0], "ease": "linear" },
                { "t": 40, "shot": "b", "pos": [10, 2, 0], "rot": [10, 350, 0], "hold": 10 },
                { "t": 60, "shot": "c", "pos": [10, 2, 10], "rot": [0, 90, 0], "cut": true },
                { "t": 80, "shot": "d", "target": "anchor:origin", "pos": [0, 1.62, 5] } ] },
              { "type": "event", "keys": [
                { "t": 0, "action": "checkpoint", "name": "start" },
                { "t": 10, "action": "shake", "power": 1, "ticks": 20 },
                { "t": 50, "action": "fade", "color": "#000000", "in": 10, "hold": 5, "out": 10 },
                { "t": 90, "action": "flash", "color": "#FFFFFF", "ticks": 4 } ] },
              { "type": "subtitle", "keys": [ { "t": 20, "text": "mce.story.t.s", "ticks": 30 } ] } ] }
            """);

    @Test
    void linearSegmentInterpolatesAndYawTakesTheShortWay() {
        Pose mid = PAN.camera(20, (t, time) -> Optional.empty()).orElseThrow();
        assertEquals(5, mid.pos().x(), EPS);
        assertEquals(5, mid.pitch(), EPS);
        assertEquals(-5, mid.yaw(), EPS, "0 -> 350 turns 10 degrees left, not 350 right");
    }

    @Test
    void holdKeepsTheShotThenCutJumps() {
        Pose held = PAN.camera(48, (t, time) -> Optional.empty()).orElseThrow();
        assertEquals(10, held.pos().x(), EPS);
        assertEquals(0, held.pos().z(), EPS, "hold 10: no move before t=50");
        Pose beforeCut = PAN.camera(59.9, (t, time) -> Optional.empty()).orElseThrow();
        assertEquals(0, beforeCut.pos().z(), EPS, "next key is a cut, so no blend into it");
        Pose afterCut = PAN.camera(60, (t, time) -> Optional.empty()).orElseThrow();
        assertEquals(10, afterCut.pos().z(), EPS);
    }

    @Test
    void targetShotLooksAtTheTarget() {
        Pose p = PAN.camera(80, PAN.resolver(t -> Optional.empty())).orElseThrow();
        assertEquals(0, p.pitch(), 1e-4, "same height as the anchor eye point");
        assertEquals(-90, p.yaw(), 1e-4, "from +Z (right) looking back to the origin is a left turn");
    }

    @Test
    void seekingEqualsPlaying() {
        // stepping tick by tick fires exactly the keys a direct jump would cover
        List<TrackKey> stepped = new ArrayList<>();
        stepped.addAll(PAN.crossed(-1, 0).stream().map(SceneTimeline.Fired::key).toList());
        for (int t = 0; t < 100; t++)
            stepped.addAll(
                    PAN.crossed(t, t + 1).stream().map(SceneTimeline.Fired::key).toList());
        assertEquals(PAN.crossed(-1, 100).stream().map(SceneTimeline.Fired::key).toList(), stepped);
        // and every continuous value depends only on time, so the state at 73 is the same either way
        double[] direct = sample(PAN, 73.25);
        for (int t = 0; t <= 73; t++) sample(PAN, t);
        assertArrayEquals(direct, sample(PAN, 73.25));
    }

    private static double[] sample(SceneTimeline tl, double t) {
        Pose p = tl.camera(t, tl.resolver(x -> Optional.empty())).orElseThrow();
        float[] shake = tl.shake(t, 42);
        return new double[] {
            p.pos().x(), p.pos().y(), p.pos().z(), p.pitch(), p.yaw(), shake[0], shake[1], tl.overlay(t)
        };
    }

    @Test
    void shakeIsDeterministicAndDecays() {
        assertArrayEquals(PAN.shake(15.5, 7), PAN.shake(15.5, 7));
        assertArrayEquals(new float[] {0, 0, 0}, PAN.shake(31, 7), "over after 20 ticks");
        assertArrayEquals(new float[] {0, 0, 0}, PAN.shake(9, 7), "not started");
    }

    @Test
    void fadeAndFlashOverlay() {
        assertEquals(0, PAN.overlay(49) >>> 24);
        assertEquals(127, PAN.overlay(55) >>> 24, 1);
        assertEquals(255, PAN.overlay(62) >>> 24, "hold");
        assertEquals(0, PAN.overlay(75) >>> 24, "faded out");
        assertEquals(0xFFFFFF, PAN.overlay(91) & 0xFFFFFF, "flash colour");
    }

    @Test
    void subtitleWindow() {
        assertTrue(PAN.subtitle(19).isEmpty());
        assertTrue(PAN.subtitle(20).isPresent());
        assertTrue(PAN.subtitle(50).isEmpty(), "shown for exactly 30 ticks");
    }

    @Test
    void freeWordsMayBeSeenTogether() {
        SceneTimeline line = parse("""
                { "schemaVersion": 1, "duration": 100, "tracks": [ { "type": "text", "keys": [
                  { "t": 10, "text": "mce.story.t.a", "ticks": 40 },
                  { "t": 30, "text": "mce.story.t.b", "ticks": 40, "at": [0.1, 0.8], "size": 6, "align": "left",
                    "comes": "letters", "color": "#FFD479", "fadeIn": 0, "gap": 2 } ] } ] }
                """);
        assertEquals(0, line.texts(9).size());
        assertEquals(1, line.texts(10).size());
        assertEquals(2, line.texts(30).size());
        assertEquals("mce.story.t.b", line.texts(50).getFirst().text(), "the first is gone after 40 ticks");
        assertEquals(List.of(0.5, 0.5), line.texts(10).getFirst().look().at(), "in the middle of the screen by itself");
    }

    @Test
    void easingsHitTheirEnds() {
        for (Easing.Kind k : Easing.Kind.values()) {
            Easing e = new Easing(k, k == Easing.Kind.CUSTOM ? "snap" : "");
            assertEquals(0, Eases.apply(e, Map.of("snap", List.of(0.0, 1.0, 0.0, 1.0)), 0), EPS, k.name());
            assertEquals(1, Eases.apply(e, Map.of("snap", List.of(0.0, 1.0, 0.0, 1.0)), 1), EPS, k.name());
        }
        assertEquals(0.5, Eases.bezier(0.25, 0.25, 0.75, 0.75, 0.5), 1e-4, "straight bezier is linear");
        assertTrue(Eases.bezier(0.42, 0, 1, 1, 0.3) < 0.3, "ease-in starts slow");
    }

    @Test
    void anchorFrameRoundTrips() {
        AnchorFrame f = new AnchorFrame(100.5, 64, -20.5, 90);
        V3 local = new V3(3, 1, -2);
        V3 back = f.toLocal(f.toWorld(local));
        assertEquals(local.x(), back.x(), EPS);
        assertEquals(local.y(), back.y(), EPS);
        assertEquals(local.z(), back.z(), EPS);
        // yaw 90 (facing west, -X): one block forward is x - 1
        V3 fwd = f.toWorld(new V3(1, 0, 0));
        assertEquals(99.5, fwd.x(), EPS);
        assertEquals(-20.5, fwd.z(), EPS);
    }

    @Test
    void cameraLooksAtAnotherPlaceByName() {
        SceneDef def = SceneDef.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("""
                                { "duration": 20, "tracks": [ { "type": "camera", "keys": [
                                  { "t": 0, "pos": [0, 1.62, 0], "target": "anchor:tower" } ] } ] }"""))
                .getOrThrow();
        AnchorFrame scene = new AnchorFrame(10, 64, 10, 0);
        // 5 blocks to the right of the scene: X is forward (south), Z is right (west)
        var places = ScenePlaces.of(def, scene, n -> Optional.of(new AnchorFrame(5, 64, 10, 0)));
        assertEquals(5, places.get("tower").z(), EPS);
        SceneTimeline tl = new SceneTimeline(def, Map.of(), ScenePlaces.read(ScenePlaces.write(places)));
        Pose p = tl.camera(0, tl.resolver(x -> Optional.empty())).orElseThrow();
        assertEquals(90, p.yaw(), 0.01);
        assertEquals(0, p.pitch(), 0.01);
    }

    @Test
    void demoSceneEvaluatesAcrossItsWholeLength() {
        var demo = TestPacks.load("demo");
        SceneDef def = demo.scenes().get(ResourceLocation.parse("demo:prologue/crash"));
        SceneTimeline tl = new SceneTimeline(def, Map.of());
        for (int t = 0; t <= tl.duration(); t++) {
            Pose p = tl.camera(t, tl.resolver(x -> Optional.empty())).orElseThrow();
            assertTrue(Double.isFinite(p.pos().x()) && Double.isFinite(p.yaw()), "t=" + t);
        }
        assertTrue(tl.actor("lyra", 100).isPresent());
    }

    private static final SceneTimeline FILM = parse("""
            { "schemaVersion": 1, "duration": 100,
              "actors": [ { "id": "a", "npc": "t:a" }, { "id": "b", "npc": "t:b" } ],
              "tracks": [
              { "type": "camera", "keys": [
                { "t": 0, "pos": [0, 0, 0], "rot": [0, 0, 0], "smooth": true },
                { "t": 40, "pos": [4, 0, 0], "rot": [0, 0, 0], "smooth": true },
                { "t": 80, "target": "actor:b", "perspective": "first", "cut": true } ] },
              { "type": "actor", "target": "a", "keys": [
                { "t": 0, "pos": [0, 0, 0], "smooth": true }, { "t": 20, "pos": [2, 0, 0], "smooth": true }, { "t": 40, "pos": [4, 0, 0] } ] },
              { "type": "actor", "target": "b", "keys": [ { "t": 0, "with": "a", "pos": [0, 0, 1] } ] },
              { "type": "anim", "target": "a", "keys": [ { "t": 0, "anim": "mce:wave" } ] },
              { "type": "anim", "target": "a", "keys": [ { "t": 10, "anim": "mce:nod", "part": "face" } ] },
              { "type": "event", "keys": [
                { "t": 10, "action": "hold", "actor": "a", "item": "minecraft:lantern" },
                { "t": 20, "action": "touch", "actor": "a", "to": "b", "at": "back", "ticks": 20, "blend": 4 } ] } ] }
            """);

    @Test
    void smoothWalkDoesNotStopAtTheMiddleKey() {
        assertEquals(2, FILM.actor("a", 20).orElseThrow().pos().x(), EPS);
        assertTrue(FILM.walk("a", 20).orElseThrow().speed() > 0.08);
        assertEquals(4, FILM.walk("a", 60).orElseThrow().distance(), 1e-3);
        assertEquals(0, FILM.walk("a", 60).orElseThrow().speed(), EPS);
    }

    @Test
    void whoGoesAlongKeepsTheirPlace() {
        Pose b = FILM.actor("b", 20).orElseThrow();
        assertEquals(2, b.pos().x(), EPS);
        assertEquals(1, b.pos().z(), EPS);
        assertTrue(FILM.walk("b", 20).orElseThrow().speed() > 0.08);
    }

    @Test
    void layersPropsTouchesAndEyes() {
        assertEquals(2, FILM.animations("a", 10).size());
        assertTrue(FILM.held("a", false, 9).isEmpty());
        assertEquals(
                "minecraft:lantern", FILM.held("a", false, 50).orElseThrow().toString());
        assertTrue(FILM.touches(19).isEmpty());
        assertEquals(1, FILM.touches(30).get(0).weight(), EPS);
        assertEquals(Optional.of("b"), FILM.throughEyes(90));
        assertTrue(FILM.throughEyes(10).isEmpty());
    }
}
