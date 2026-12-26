package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Shots of the camera, and many keys changed at once on the scale of a scene (D184). */
class CutTest {
    private static final ShotKeys.View VIEW = new ShotKeys.View(new V3(3, 2, 0), 5, 90, 0, 60);

    private static JsonObject scene(String tracks) {
        return JsonParser.parseString(("{'duration':200,'tracks':[" + tracks + "]}").replace('\'', '"'))
                .getAsJsonObject();
    }

    private static JsonObject film() {
        return scene("{'type':'camera','keys':[{'t':0,'pos':[0,0,0],'rot':[0,0,0]},"
                + "{'t':50,'pos':[1,0,0],'rot':[0,0,0],'cut':true},{'t':99,'pos':[2,0,0],'rot':[0,0,0]},"
                + "{'t':150,'shot':'pass','pos':[3,0,0],'rot':[0,0,0]}]},"
                + "{'type':'subtitle','keys':[{'t':10,'text':'a','ticks':30},{'t':60,'text':'b','ticks':20}]}");
    }

    private static List<Integer> times(JsonObject s, int track) {
        return SceneKeys.keys(s, track).asList().stream()
                .map(k -> Shots.time(k.getAsJsonObject()))
                .toList();
    }

    private static void reads(JsonObject s) {
        SceneDef.CODEC.parse(JsonOps.INSTANCE, s).getOrThrow();
    }

    @Test
    void aFilmIsMadeOfShots() {
        List<Shots.Shot> all = Shots.of(film());
        assertEquals(3, all.size());
        assertEquals(List.of(0, 50, 150), all.stream().map(Shots.Shot::from).toList());
        assertEquals(List.of(50, 150, 200), all.stream().map(Shots.Shot::till).toList());
        assertEquals(Shots.Way.GO, Shots.way(all.get(1)));
        assertEquals(2, Shots.at(film(), 149).number());
        assertEquals(0, Shots.passing(film(), all.get(1)));
    }

    @Test
    void aBorderBetweenShotsTakesTheirPointsAlong() {
        JsonObject s = film();
        List<Shots.Shot> all = Shots.of(s);
        Shots.border(s, all.get(0), all.get(1), 100);
        assertEquals(List.of(0, 100, 125, 150), times(s, 0));
        Shots.border(s, Shots.of(s).get(0), Shots.of(s).get(1), 500); // not over the next one
        assertEquals(List.of(0, 148, 149, 150), times(s, 0));
        reads(s);
    }

    @Test
    void aShotIsComeToSmoothly() {
        JsonObject s = film();
        Shots.passing(s, Shots.of(s).get(1), 20);
        assertEquals(3, Shots.of(s).size(), "still a shot of its own");
        assertEquals(20, Shots.passing(s, Shots.of(s).get(1)));
        assertEquals(30, SceneKeys.number(SceneKeys.key(s, 0, 0), "hold"));
        Shots.passing(s, Shots.of(s).get(1), 0);
        assertFalse(SceneKeys.key(s, 0, 0).has("hold"));
        reads(s);
    }

    @Test
    void readyWaysOfTheCamera() {
        JsonObject s = film();
        Shots.go(s, Shots.of(s).get(0), VIEW);
        assertEquals(List.of(0, 49, 50, 99, 150), times(s, 0));
        Shots.around(s, Shots.of(s).get(1), VIEW, "player", V3.ZERO, 90);
        Shots.Shot round = Shots.of(s).get(1);
        assertEquals(Shots.Way.AROUND, Shots.way(round));
        assertEquals(4, round.keys().size());
        assertEquals(SceneKeys.vec(0, 2, 3), round.last().get("pos"));
        Shots.follow(s, round, VIEW, "actor:kai", new V3(1, 1, 0));
        assertEquals(Shots.Way.FOLLOW, Shots.way(Shots.of(s).get(1)));
        assertEquals(SceneKeys.vec(2, 1, 0), Shots.of(s).get(1).first().get("offset"));
        Shots.eyes(s, Shots.of(s).get(1), "player");
        assertEquals(Shots.Way.EYES, Shots.way(Shots.of(s).get(1)));
        Shots.free(s, Shots.of(s).get(1), VIEW);
        assertEquals(Shots.Way.STILL, Shots.way(Shots.of(s).get(1)));
        assertEquals(3, Shots.of(s).size());
        reads(s);
    }

    @Test
    void aNewShotCutsTheOldOne() {
        JsonObject s = film();
        JsonObject k = Shots.begin(s, 70, VIEW);
        assertTrue(k.get("cut").getAsBoolean());
        assertEquals(4, Shots.of(s).size());
        JsonObject empty = scene("");
        assertFalse(Shots.begin(empty, 0, VIEW).has("cut"));
        reads(empty);
    }

    @Test
    void manyKeysGoTogether() {
        JsonObject s = film();
        Picks p = new Picks();
        p.only(Shots.of(s).get(1).keys());
        p.add(SceneKeys.key(s, 1, 0));
        var from = CutEdit.times(s, p);
        CutEdit.shift(s, from, -40); // the words stand at 10, so 10 at the most
        assertEquals(List.of(0, 40, 89, 150), times(s, 0));
        assertEquals(List.of(0, 60), times(s, 1));
        CutEdit.shift(s, from, 105);
        assertEquals(List.of(0, 150, 155, 204), times(s, 0));
        assertEquals(204, SceneKeys.duration(s), "the scene is as long as its keys");
        assertEquals(3, p.size());
        CutEdit.delete(s, p);
        assertEquals(List.of(0, 150), times(s, 0));
        assertEquals(List.of(60), times(s, 1));
        assertTrue(p.empty());
    }

    @Test
    void whatIsLeftOfAShotStillBeginsWithACut() {
        JsonObject s = film();
        Picks p = new Picks();
        p.only(SceneKeys.key(s, 0, 1));
        CutEdit.delete(s, p);
        assertEquals(3, Shots.of(s).size());
        assertEquals(99, Shots.of(s).get(1).from());
    }

    @Test
    void copiesKeepTheirDistances() {
        JsonObject s = film();
        Picks p = new Picks();
        p.add(SceneKeys.key(s, 1, 0));
        p.add(SceneKeys.key(s, 1, 1));
        var made = CutEdit.paste(s, CutEdit.copy(s, p), 100, null);
        assertEquals(List.of(10, 60, 100, 150), times(s, 1));
        assertSame(SceneKeys.key(s, 1, 2), made.get(0));
    }

    @Test
    void whatOneDoesAnotherOneCanDo() {
        JsonObject s = scene("{'type':'anim','target':'kai','keys':[{'t':5,'anim':'mce:wave'}]}");
        Picks p = new Picks();
        p.add(SceneKeys.key(s, 0, 0));
        CutEdit.paste(s, CutEdit.copy(s, p), 20, "zuri");
        assertEquals("zuri", SceneKeys.track(s, 1).get("target").getAsString());
        assertEquals(List.of(20), times(s, 1));
    }

    @Test
    void roomIsMadeAndTaken() {
        JsonObject s = film();
        CutEdit.room(s, 55, 20);
        assertEquals(List.of(0, 50, 119, 170), times(s, 0));
        assertEquals(List.of(10, 80), times(s, 1));
        assertEquals(220, SceneKeys.duration(s));
        CutEdit.room(s, 55, -100); // only up to the first key after it
        assertEquals(List.of(10, 55), times(s, 1));
        assertEquals(195, SceneKeys.duration(s));
    }

    @Test
    void endsArePulled() {
        JsonObject s = film(), words = SceneKeys.key(s, 1, 0);
        assertTrue(CutEdit.stretches(words));
        CutEdit.till(words, 60);
        assertEquals(50, SceneKeys.number(words, "ticks"));
        CutEdit.from(s, 1, words, 20);
        assertEquals(20, Shots.time(words));
        assertEquals(40, SceneKeys.number(words, "ticks"));
    }

    @Test
    void oneStateAtAMoment() {
        JsonObject s = film();
        Picks p = new Picks();
        p.add(SceneKeys.key(s, 0, 1));
        CutEdit.shift(s, CutEdit.times(s, p), 49);
        CutEdit.settle(s, p);
        assertEquals(List.of(0, 99, 100, 150), times(s, 0));
    }
}
