package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import org.junit.jupiter.api.Test;

class AnswersTest {
    private static JsonObject json(String s) {
        return JsonParser.parseString(s.replace('\'', '"')).getAsJsonObject();
    }

    private static int mark(JsonObject scene, String name) {
        for (Suggest.Option o : Suggest.checkpoints(new DocTree("scene", "a:b", scene)))
            if (o.value().equals(name))
                return Math.round(Float.parseFloat(o.label().replace("s", "")) * 20);
        return -1;
    }

    @Test
    void everyNewWayGetsItsOwnPartOfTheScene() {
        JsonObject scene = json("{'duration':100,'tracks':[]}");
        assertEquals("path_1", Answers.path(scene));
        assertEquals("path_2", Answers.path(scene));
        int one = mark(scene, "path_1"), two = mark(scene, "path_2"), end = mark(scene, "end");
        assertTrue(100 < one && one + Answers.PATH <= two && two + Answers.PATH <= end, one + " " + two + " " + end);
        SceneDef s = SceneDef.CODEC.parse(JsonOps.INSTANCE, scene).getOrThrow();
        assertTrue(s.duration() > end);
        long jumps = SceneKeys.keys(scene, 0).asList().stream()
                .filter(k -> k.getAsJsonObject().get("action").getAsString().equals("jump"))
                .count();
        assertEquals(2, jumps, "what was before and the first way both skip what follows");
    }

    @Test
    void aHandAndAnAnimationLiveSideBySide() {
        JsonObject key = json("{'t':0,'action':'control','cursor':true,'keys':[]}");
        assertTrue(Answers.choice(key) && Answers.cursor(key));
        for (int i = 0; i < 6; i++) Answers.add(key, "x");
        assertEquals(Answers.MOST, Answers.of(key).size());
        JsonObject a = Answers.answer(key, 0);
        Answers.reach(a, "left", "sword", new V3(0, 0.1, 0));
        Answers.anim(a, "mce:think");
        assertEquals("left", Answers.hand(a));
        assertEquals(2, a.getAsJsonArray("hover").size());
        Answers.reach(a, "right", "", new V3(1, 1, 0));
        assertFalse(Answers.lean(a, true).orElseThrow().has("to"));
        Answers.drop(a, true);
        Answers.anim(a, "");
        assertFalse(a.has("hover"));
        Answers.lead(a, "go", "path_1");
        assertEquals("path_1", Answers.goes(a));
        Answers.lead(a, "", "");
        assertFalse(a.has("then"));
    }

    @Test
    void whatIsAddedFindsItsTrack() {
        JsonObject scene = json("{'duration':100,'tracks':[]}");
        SceneOffers.whole(scene, json("{'type':'camera','keys':[{'t':0,'pos':[1,1,1]}]}"), 0);
        SceneOffers.whole(scene, json("{'type':'camera','keys':[{'t':0,'pos':[2,1,1]}]}"), 20);
        SceneOffers.whole(scene, json("{'type':'camera','keys':[{'t':0,'pos':[3,1,1]}]}"), 20);
        SceneOffers.whole(scene, json("{'t':0,'action':'fade','in':5}"), 0);
        SceneOffers.whole(scene, json("{'t':0,'action':'flash'}"), 5);
        SceneOffers.whole(scene, json("{'t':0,'action':'weather','weather':'rain'}"), 5);
        assertEquals(3, SceneKeys.tracks(scene).size());
        assertEquals(2, SceneKeys.keys(scene, 0).size(), "one camera, and a better shot takes the place of the old");
        assertEquals(2, SceneKeys.keys(scene, 1).size());
        assertEquals("world", SceneKeys.track(scene, 2).get("type").getAsString());
    }

    @Test
    void aCameraSeesThroughTheEyesWithOneChoice() {
        JsonObject k = json("{'t':5,'pos':[1,2,3],'rot':[0,0,0],'cut':true}");
        assertEquals("side", CameraView.of(k));
        CameraView.set(k, "eyes player");
        assertEquals("eyes player", CameraView.of(k));
        assertFalse(k.has("pos"));
        assertTrue(k.get("cut").getAsBoolean() && k.get("t").getAsInt() == 5);
        CameraView.set(k, "behind actor:lyra");
        assertEquals("behind actor:lyra", CameraView.of(k));
        JsonObject scene = json("{'duration':100,'tracks':[{'type':'camera','keys':[]}]}");
        SceneKeys.keys(scene, 0).add(k);
        assertTrue(SceneDef.CODEC.parse(JsonOps.INSTANCE, scene).result().isPresent());
    }
}
