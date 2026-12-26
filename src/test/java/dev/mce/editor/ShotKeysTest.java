package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.data.model.V3;
import org.junit.jupiter.api.Test;

/** The camera led by the mouse and copied keys (D38). */
class ShotKeysTest {
    private static final ShotKeys.View VIEW = new ShotKeys.View(new V3(1, 2, 3), 0, 90, 0, 60);

    private static JsonObject json(String s) {
        return JsonParser.parseString(s.replace('\'', '"')).getAsJsonObject();
    }

    private static JsonObject scene(String tracks) {
        return json("{'duration':100,'tracks':[" + tracks + "]}");
    }

    private static void vec(JsonObject k, String field, double x, double y, double z) {
        assertEquals(SceneKeys.vec(x, y, z), k.get(field), field);
    }

    @Test
    void aMomentBetweenKeysGetsItsOwnKey() {
        JsonObject s = scene("{'type':'camera','keys':[{'t':0,'cut':true,'smooth':true,'pos':[0,0,0],'rot':[0,0,0]},"
                + "{'t':50,'pos':[5,0,0],'rot':[0,0,0]}]}");
        int at = ShotKeys.at(s, ShotKeys.track(s, 20), 20, VIEW);
        JsonObject k = SceneKeys.key(s, 0, at);
        assertEquals(1, at);
        assertFalse(k.has("cut"));
        assertTrue(k.has("smooth"));
        vec(k, "pos", 1, 2, 3);
        assertEquals(1, ShotKeys.at(s, 0, 20, VIEW), "the same key the second time");
    }

    @Test
    void itMovesTheWayItLooks() { // yaw 90 looks along Z, its right is -X
        JsonObject k = json("{'t':0,'pos':[1,2,3],'rot':[0,90,0]}");
        ShotKeys.slide(k, VIEW, V3.ZERO, 0, 0, 2);
        vec(k, "pos", 1, 2, 5);
        ShotKeys.slide(k, VIEW, V3.ZERO, 2, 1, 0);
        vec(k, "pos", -1, 3, 3);
        ShotKeys.slide(k, new ShotKeys.View(V3.ZERO, 90, 0, 0, 60), V3.ZERO, 0, 0, 1);
        vec(k, "pos", 0, -1, 0);
    }

    @Test
    void aTargetStaysUntilTheCameraIsAimedByHand() {
        JsonObject k = json("{'t':0,'pos':[1,2,3],'target':[5,1,0]}");
        ShotKeys.slide(k, VIEW, V3.ZERO, 0, 1, 0);
        assertTrue(k.has("target") && !k.has("rot"));
        ShotKeys.turn(k, VIEW, 10, 20);
        assertFalse(k.has("target"));
        vec(k, "rot", 10, 110, 0);
    }

    @Test
    void aShotThatFollowsKeepsFollowing() {
        JsonObject k = json("{'t':0,'follow':true,'target':'player','offset':[-3,1,0]}");
        ShotKeys.slide(k, VIEW, new V3(-3, 1, 0), 0, 0, 1);
        vec(k, "offset", -3, 1, 1);
        ShotKeys.turn(k, VIEW, 5, 0);
        assertTrue(k.has("target") && !k.has("pos"));
    }

    @Test
    void aCopyGoesWhereItBelongs() {
        String lamp = "{'type':'prop','target':'lamp','keys':[{'t':0,'pos':[1,0,0]},{'t':40,'pos':[2,0,0]}]}";
        String book = "{'type':'prop','target':'book','keys':[{'t':0}]}";
        JsonObject s = scene(lamp + "," + book);
        SceneClip c = SceneClip.copy(s, 0, 0);
        assertEquals(0, c.paste(s, -1, 40)[0]);
        assertEquals(2, SceneKeys.keys(s, 0).size(), "one state at a moment");
        assertEquals(1, c.paste(s, 1, 60)[0], "into the picked track of things");
        JsonObject other = scene("");
        assertEquals(0, c.paste(other, -1, 5)[0]);
        assertEquals("lamp", SceneKeys.track(other, 0).get("target").getAsString());
        assertEquals(5, SceneKeys.number(SceneKeys.key(other, 0, 0), "t"));
    }
}
