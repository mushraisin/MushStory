package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import dev.mce.editor.BoneKeys.Mark;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BoneKeysTest {
    private final JsonArray keys = json("[{'t':0,'rot':{'head':[1,0,0],'body':[2,0,0]}},"
            + "{'t':10,'ease':'linear','rot':{'head':[3,0,0]},'pos':{'head':[4,0,0]},'face':{'look':[1,0,0]}},"
            + "{'t':20,'free':true}]");

    private static JsonArray json(String s) {
        return JsonParser.parseString(s.replace('\'', '"')).getAsJsonArray();
    }

    @Test
    void oneBoneMovesInTimeWithoutTheOthers() {
        assertEquals(
                json("[{'t':0,'rot':{'body':[2,0,0]}},{'t':5,'rot':{'head':[1,0,0]}},"
                        + "{'t':10,'ease':'linear','rot':{'head':[3,0,0]},'pos':{'head':[4,0,0]},'face':{'look':[1,0,0]}},"
                        + "{'t':20,'free':true}]"),
                BoneKeys.shift(keys, Set.of(new Mark("head", 0)), 5));
    }

    @Test
    void aFaceKeepsAllItsFields() {
        JsonArray face =
                json("[{'t':0,'face':{'mouth':[1,0,0]},'faceSize':{'mouth':[2,1,1]},'facePos':{'left_eye':[1,0,5]}}]");
        assertEquals(
                json(
                        "[{'t':0,'facePos':{'left_eye':[1,0,5]}},{'t':4,'face':{'mouth':[1,0,0]},'faceSize':{'mouth':[2,1,1]}}]"),
                BoneKeys.shift(face, Set.of(new Mark("mouth", 0)), 4));
        PoseKeys.mirror(face.get(0).getAsJsonObject());
        assertEquals(
                json("[{'right_eye':[-1,0,-5]}]").get(0),
                face.get(0).getAsJsonObject().get("facePos"));
        assertEquals(
                json("[{'mouth':[2,1,1]}]").get(0),
                face.get(0).getAsJsonObject().get("faceSize"));
    }

    @Test
    void whatIsMovedTakesThePlaceOfWhatWasThere() {
        JsonArray out = BoneKeys.shift(keys, Set.of(new Mark("head", 10)), -10);
        assertEquals(
                json("[{'t':0,'rot':{'body':[2,0,0],'head':[3,0,0]},'pos':{'head':[4,0,0]}},"
                        + "{'t':10,'ease':'linear','face':{'look':[1,0,0]}},{'t':20,'free':true}]"),
                out);
    }

    @Test
    void keysAreRemovedCopiedAndPasted() {
        assertEquals(List.of(new Mark("head", 10), new Mark("look", 10)), BoneKeys.at(keys, 10));
        assertEquals(List.of(new Mark("", 20)), BoneKeys.at(keys, 20));
        assertEquals(2, BoneKeys.without(keys, Set.of(new Mark("", 20))).size());
        assertEquals(2, BoneKeys.without(keys, Set.copyOf(BoneKeys.at(keys, 0))).size());
        JsonArray copied = BoneKeys.copy(keys, Set.of(new Mark("look", 10), new Mark("", 20)));
        assertEquals(json("[{'t':0,'ease':'linear','face':{'look':[1,0,0]}},{'t':10,'free':true}]"), copied);
        JsonArray there = BoneKeys.paste(json("[{'t':3,'rot':{'body':[1,1,1]}}]"), copied, 3);
        assertEquals(json("[{'t':3,'rot':{'body':[1,1,1]},'face':{'look':[1,0,0]}},{'t':13,'free':true}]"), there);
    }

    @Test
    void anAnimationKeepsItsLastKey() {
        JsonArray one = json("[{'t':0,'rot':{'head':[1,0,0]}}]");
        assertEquals(one, BoneKeys.without(one, Set.of(new Mark("head", 0))));
    }
}
