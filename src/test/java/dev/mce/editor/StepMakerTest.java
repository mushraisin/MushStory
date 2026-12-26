package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.editor.Step.Does;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Scenes made of steps (D120). */
class StepMakerTest {
    private final JsonObject scene = JsonParser.parseString("""
            {"duration":100,"actors":[
              {"id":"lyra","npc":"demo:lyra","spawn":[6,0,0]},{"id":"marko","npc":"demo:marko","spawn":[3,0,3]}],
             "props":[{"id":"lamp","item":"minecraft:lantern"}],
             "tracks":[{"type":"prop","target":"lamp","keys":[{"t":0,"pos":[0,0.1,5]}]}]}""").getAsJsonObject();
    private int time;

    private StepMaker.Made add(Does does, String who, String to, String with, String words) {
        return add(new Step(does, who, to, null, with, words));
    }

    private StepMaker.Made add(Step s) {
        assertTrue(s.ready(), s + " is not ready");
        var made = StepMaker.make(scene, s, time, false, true, (a, b) -> 1, w -> "mce.story.demo.x.text1");
        time = made.till();
        line();
        return made;
    }

    private SceneTimeline line() {
        var read = SceneDef.CODEC.parse(JsonOps.INSTANCE, scene);
        return new SceneTimeline(read.getOrThrow(e -> new AssertionError(e + "\n" + scene)), Map.of());
    }

    private double apart(String a, String b, int t) {
        V3 x = line().actor(a, t).orElseThrow().pos(),
                y = line().actor(b, t).orElseThrow().pos();
        return Math.hypot(x.x() - y.x(), x.z() - y.z());
    }

    @Test
    void everyStepIsAValidScene() {
        var spot = new Step.Spot(new V3(2, 0.5, 2), new V3(2, 0, 1), -90);
        for (Does d : Does.values()) {
            String to =
                    d.needs(Step.Need.THING) ? "lamp" : d.may(Step.Need.BODY) || d.needs(Step.Need.ANY) ? "lyra" : "";
            add(new Step(d, "player", to, d.may(Step.Need.PLACE) ? spot : null, d == Does.SHOW ? "nod" : "", "Hello."));
        }
        for (Step.Gesture g : Step.GESTURES)
            assertNotNull(
                    getClass().getResource("/data/mce/mce/animations/" + g.id() + ".json"), "no animation " + g.id());
        assertTrue(line().duration() >= time);
    }

    @Test
    void comesTakesAndGives() {
        var took = add(Does.TAKE, "marko", "lamp", "", "");
        assertEquals("marko", new StepBody(scene).carried("marko", took.till()) == null ? "" : "marko");
        var gave = add(Does.GIVE, "marko", "lyra", "", "");
        assertEquals(0.85, apart("marko", "lyra", gave.till()), 0.1);
        assertEquals("lamp", new StepBody(scene).carried("lyra", gave.till()));
        assertNull(new StepBody(scene).carried("marko", gave.till()));
        assertEquals(6, line().actor("lyra", gave.till()).orElseThrow().pos().x(), 0.01, "the one who takes stays");
        // they look at each other
        double a = line().actor("marko", gave.till()).orElseThrow().yaw(),
                b = line().actor("lyra", gave.till()).orElseThrow().yaw();
        assertEquals(180, Math.abs(Math.IEEEremainder(a - b, 360)), 1);
    }

    @Test
    void aTalkIsFilmedFromOneSide() {
        add(Does.SAY, "lyra", "marko", "", "Where have you been?");
        add(Does.SAY, "marko", "lyra", "", "Far away.");
        add(Does.SAY, "lyra", "marko", "", "All right.");
        add(Does.SAY, "lyra", "marko", "", "Sit down.");
        var camera = SceneKeys.keys(scene, SceneKeys.find(scene, "camera"));
        String[] is = {"both", "shoulder", "shoulder", "face"};
        assertEquals(is.length, camera.size());
        V3 a = line().actor("lyra", time).orElseThrow().pos(),
                b = line().actor("marko", time).orElseThrow().pos();
        double side = 0;
        for (int i = 0; i < is.length; i++) {
            JsonObject k = camera.get(i).getAsJsonObject();
            assertEquals(is[i], k.get("shot").getAsString());
            V3 c = StepShots.vec(k, "pos");
            double cross = (b.x() - a.x()) * (c.z() - a.z()) - (b.z() - a.z()) * (c.x() - a.x());
            if (i > 0) assertTrue(cross * side > 0, "the camera went over to the other side at shot " + i);
            side = cross;
        }
    }

    @Test
    void whatComesLaterWaits() {
        add(Does.SAY, "lyra", "marko", "", "One.");
        int middle = time;
        add(Does.SAY, "lyra", "marko", "", "Three.");
        int whole = SceneKeys.duration(scene);
        time = middle;
        int added = add(Does.PAUSE, "", "", "", "").till() - middle;
        assertEquals(whole + added, SceneKeys.duration(scene));
        var words = SceneKeys.keys(scene, SceneKeys.find(scene, "subtitle"));
        assertEquals(middle + added, SceneKeys.number(words.get(1).getAsJsonObject(), "t"));
        assertEquals(0, SceneKeys.number(words.get(0).getAsJsonObject(), "t"));
    }

    @Test
    void getsUpFromTheChairBeforeGoing() {
        add(new Step(Does.SIT, "marko", "", new Step.Spot(new V3(2, 0.1, 2), new V3(2, 0, 1), -90), "", ""));
        assertEquals(0.1, line().actor("marko", time).orElseThrow().pos().y(), 0.001);
        add(Does.GO, "marko", "lyra", "", "");
        assertEquals(0, line().actor("marko", time).orElseThrow().pos().y(), 0.001);
        var anims = line().animations("marko", time).getFirst();
        assertEquals("mce:none", anims.getLast().anim().toString());
    }

    @Test
    void theCameraStaysOutOfTheWall() {
        StepMaker.make(
                scene,
                new Step(Does.SAY, "lyra", "marko", null, "", "Hm."),
                0,
                false,
                true,
                (from, to) -> 0.5,
                w -> "mce.story.demo.x.text1");
        JsonObject k = SceneKeys.key(scene, SceneKeys.find(scene, "camera"), 0);
        V3 c = StepShots.vec(k, "pos");
        assertTrue(Math.hypot(c.x() - 4.5, c.z() - 1.5) < 2.6, "too far: " + c);
    }

    @Test
    void nobodyStandsBeforeTheCamera() {
        scene.getAsJsonArray("actors").get(1).getAsJsonObject().add("spawn", SceneKeys.vec(4.4, 0, 3));
        add(Does.GO, "player", "lyra", "", "");
        V3 c = StepShots.vec(SceneKeys.key(scene, SceneKeys.find(scene, "camera"), 0), "pos");
        assertTrue(Math.hypot(c.x() - 4.4, c.z() - 3) > 1, "the camera is in somebody's head: " + c);
    }

    private JsonObject note(int i) {
        return StepNotes.get(scene, i);
    }

    @Test
    void remembersItsSteps() {
        add(Does.GO, "marko", "lyra", "", "");
        add(Does.TALK, "marko", "lyra", "", "");
        assertEquals(5, StepNotes.all(scene).size(), "a ready one is all it is made of");
        for (int i = 0; i < 5; i++) {
            assertTrue(StepNotes.untouched(scene, note(i)), "step " + i);
            if (i > 0) assertEquals(StepNotes.till(note(i - 1)), StepNotes.from(note(i)));
        }
        StepEdits.again(scene, 0, (a, b) -> 1, Map.of());
        String all = scene.toString();
        StepEdits.again(scene, 0, (a, b) -> 1, Map.of());
        assertEquals(5, StepNotes.all(scene).size());
        assertEquals(all, scene.toString(), "made again it is the same");
    }

    @Test
    void changedStepMovesWhatIsLater() {
        add(Does.GO, "marko", "lyra", "", "");
        add(Does.SAY, "marko", "lyra", "", "Hello.");
        add(Does.TAKE, "marko", "lamp", "", "");
        int was = StepNotes.from(note(1)), length = line().duration();
        var far = new Step(Does.GO, "marko", "", new Step.Spot(new V3(-12, 0, 3), null, 0), "", "");
        var made = StepEdits.change(scene, 0, far, true, (a, b) -> 1, w -> w);
        assertEquals(made.till(), StepNotes.from(note(1)));
        assertTrue(made.till() > was);
        assertEquals(length + made.till() - was, line().duration());
        StepEdits.again(scene, 1, (a, b) -> 1, Map.of("mce.story.demo.x.text1", "Hello."));
        int says = StepNotes.from(note(1)) + 20;
        assertEquals(-12, line().actor("marko", says).orElseThrow().pos().x(), 0.01, "speaks where he came to");
        assertEquals("marko", new StepBody(scene).carried("marko", StepNotes.till(note(2))) == null ? "" : "marko");
        assertEquals(
                "Hello.",
                StepNotes.step(scene, note(1), Map.of("mce.story.demo.x.text1", "Hello."))
                        .words());
    }

    @Test
    void aStepInTheMiddleKnowsWhereEverybodyIs() {
        add(Does.GO, "marko", "lyra", "", "");
        int half = time;
        add(Does.SAY, "marko", "lyra", "", "Hello.");
        StepMaker.make(
                scene, new Step(Does.HUG, "marko", "lyra", null, "", ""), half, false, true, (a, b) -> 1, w -> w);
        assertEquals("hug", note(1).get("does").getAsString());
        assertTrue(apart("marko", "lyra", StepNotes.till(note(1)) - 10) < 0.7);
        assertEquals(
                6,
                line().actor("lyra", StepNotes.till(note(1)))
                        .orElseThrow()
                        .pos()
                        .x(),
                0.01);
    }

    @Test
    void takenOutStepLeavesNothing() {
        add(Does.SAY, "marko", "lyra", "", "Hello.");
        int says = StepNotes.till(note(0));
        add(Does.HUG, "marko", "lyra", "", "");
        add(Does.SAY, "lyra", "marko", "", "Hello.");
        int length = line().duration(), hug = StepNotes.till(note(1)) - says;
        StepEdits.remove(scene, 1);
        assertEquals(length - hug, line().duration());
        assertEquals(says, StepNotes.from(note(1)));
        assertFalse(scene.toString().contains("touch"));
        StepEdits.remove(scene, 1);
        StepEdits.remove(scene, 0);
        assertFalse(scene.has("editor"));
        assertFalse(scene.toString().contains("subtitle"));
        line();
    }

    @Test
    void whatWasChangedByHandStays() {
        add(Does.GO, "marko", "lyra", "", "");
        add(Does.SAY, "marko", "lyra", "", "Hello.");
        int camera = SceneKeys.find(scene, "camera");
        SceneKeys.key(scene, camera, SceneKeys.keys(scene, camera).size() - 1).addProperty("fov", 33);
        assertFalse(StepNotes.untouched(scene, note(1)));
        StepEdits.again(scene, 0, (a, b) -> 1, Map.of());
        assertTrue(scene.toString().contains("\"fov\":33"));
    }
}
