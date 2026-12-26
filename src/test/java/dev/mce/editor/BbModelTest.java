package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.runtime.story.GeoFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class BbModelTest {
    private static JsonObject json(String s) {
        return JsonParser.parseString(s.replace('\'', '"')).getAsJsonObject();
    }

    private static JsonObject bone(BbModel.Made m, String name) {
        JsonArray bones = m.geo()
                .getAsJsonArray("minecraft:geometry")
                .get(0)
                .getAsJsonObject()
                .getAsJsonArray("bones");
        for (JsonElement b : bones)
            if (b.getAsJsonObject().get("name").getAsString().equals(name)) return b.getAsJsonObject();
        throw new AssertionError("no bone " + name);
    }

    private static final String TEXTURE = "{'uuid':'t','source':'data:image/png;base64,AAAA'}";

    /** One cube in an arm, with a key of 30 10 5 degrees and a shift of 1 2 3. */
    private static JsonObject arm(String version, String format) {
        return json("{'meta':{'format_version':'" + version + "','model_format':'" + format + "'},"
                + "'resolution':{'width':32,'height':32},'textures':[" + TEXTURE + "],"
                + "'elements':[{'uuid':'c','from':[4,12,-2],'to':[8,24,2],'origin':[6,20,0],'rotation':[10,20,30],"
                + "'faces':{'north':{'uv':[1,2,5,14],'texture':0},'up':{'uv':[5,0,9,4],'texture':0},"
                + "'down':{'uv':[0,0,1,1],'texture':null}}}],"
                + "'outliner':[{'uuid':'g','name':'arm','origin':[5,22,0],'rotation':[1,2,3],'children':['c']}],"
                + "'animations':[{'name':'animation.man.Wave Hand','loop':'loop','length':1,'animators':{'g':{'name':'arm',"
                + "'type':'bone','keyframes':["
                + "{'channel':'rotation','time':0.5,'data_points':[{'x':'30','y':10,'z':'5'}],'interpolation':'linear'},"
                + "{'channel':'position','time':0,'data_points':[{'x':1,'y':2,'z':'math.sin(3)'}]}]}}}]}");
    }

    @Test
    void placesAndTurnsAreSeenFromTheOtherSide() throws IOException {
        BbModel.Made m = BbModel.read(arm("4.10", "bedrock"));
        JsonObject arm = bone(m, "arm");
        assertEquals("[-5.0,22.0,0.0]", arm.get("pivot").toString());
        assertEquals("[-1.0,-2.0,3.0]", arm.get("rotation").toString());
        JsonObject cube = arm.getAsJsonArray("cubes").get(0).getAsJsonObject();
        assertEquals("[-8.0,12.0,-2.0]", cube.get("origin").toString());
        assertEquals("[4.0,12.0,4.0]", cube.get("size").toString());
        assertEquals("[-6.0,20.0,0.0]", cube.get("pivot").toString());
        assertEquals("[-10.0,-20.0,30.0]", cube.get("rotation").toString());
        JsonObject uv = cube.getAsJsonObject("uv");
        assertEquals(
                "{\"uv\":[1.0,2.0],\"uv_size\":[4.0,12.0]}", uv.get("north").toString());
        assertEquals("{\"uv\":[9.0,4.0],\"uv_size\":[-4.0,-4.0]}", uv.get("up").toString());
        assertFalse(uv.has("down"), "a face without a picture is not drawn");
    }

    @Test
    void blocksAreMovedToTheMiddle() throws IOException {
        JsonObject cube = bone(BbModel.read(arm("4.10", "java_block")), "arm")
                .getAsJsonArray("cubes")
                .get(0)
                .getAsJsonObject();
        assertEquals("[0.0,12.0,-10.0]", cube.get("origin").toString());
    }

    @Test
    void keysOfOldAndNewProjectsHaveOtherSigns() throws IOException {
        for (String version : new String[] {"4.10", "5.0"}) {
            JsonObject moves = BbModel.read(arm(version, "free")).moves();
            assertEquals(List.of("wave_hand"), BbModel.names(moves));
            JsonObject wave = moves.getAsJsonObject("animations").getAsJsonObject("wave_hand");
            assertTrue(wave.get("loop").getAsBoolean());
            JsonObject arm = wave.getAsJsonObject("bones").getAsJsonObject("arm");
            boolean old = version.startsWith("4");
            assertEquals(
                    old ? "[30.0,10.0,5.0]" : "[-30.0,-10.0,5.0]",
                    arm.getAsJsonObject("rotation")
                            .getAsJsonObject("0.5")
                            .get("vector")
                            .toString());
            assertEquals(
                    old ? "[1.0,2.0,\"math.sin(3)\"]" : "[-1.0,2.0,\"math.sin(3)\"]",
                    arm.getAsJsonObject("position")
                            .getAsJsonObject("0.0")
                            .get("vector")
                            .toString());
        }
    }

    @Test
    void stepsJumpAndCurvesGoThroughTheirKeys() throws IOException {
        JsonObject p = arm("4.10", "free");
        JsonObject hand = p.getAsJsonArray("animations")
                .get(0)
                .getAsJsonObject()
                .getAsJsonObject("animators")
                .getAsJsonObject("g");
        hand.add(
                "keyframes",
                json("{'a':[{'channel':'rotation','time':0,'data_points':[{'x':0}],'interpolation':'step'},"
                                + "{'channel':'rotation','time':1,'data_points':[{'x':90}],'interpolation':'catmullrom'},"
                                + "{'channel':'rotation','time':2,'data_points':[{'x':0}],'interpolation':'catmullrom'}]}")
                        .get("a"));
        JsonObject r = BbModel.read(p)
                .moves()
                .getAsJsonObject("animations")
                .getAsJsonObject("wave_hand")
                .getAsJsonObject("bones")
                .getAsJsonObject("arm")
                .getAsJsonObject("rotation");
        assertEquals(0, x(r, "0.999"));
        assertEquals(90, x(r, "1.0"));
        assertFalse(r.has("0.5"), "nothing moves before the jump");
        assertEquals(0, x(r, "2.0"));
        assertTrue(x(r, "1.5") > 45, "a curve, not a line: " + x(r, "1.5"));
    }

    private static double x(JsonObject track, String t) {
        return track.getAsJsonObject(t).getAsJsonArray("vector").get(0).getAsDouble();
    }

    @Test
    void whatIsNoModelIsRefused() {
        assertThrows(IOException.class, () -> BbModel.read(json("{}")));
        JsonObject without = arm("5.0", "free");
        without.remove("textures");
        assertEquals(
                "mce.editor.model.no_texture",
                assertThrows(IOException.class, () -> BbModel.read(without)).getMessage());
    }

    @Test
    void theFoxOfTheSelfTestIsWhole() throws IOException {
        JsonObject project = json(Files.readString(Path.of("selftest/files/Лисичка.bbmodel")));
        BbModel.Made m = BbModel.read(project);
        assertEquals(2, m.sheets().size());
        assertEquals(80, m.height(), "one picture under the other");
        assertEquals("fox", bone(m, "body").get("parent").getAsString());
        JsonObject scarf = bone(m, "body").getAsJsonArray("cubes").get(1).getAsJsonObject();
        JsonArray at = scarf.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv");
        assertEquals(64, at.get(1).getAsDouble());
        assertEquals(List.of("idle", "walk", "sit_down", "nod"), BbModel.names(m.moves()));
        GeoFiles.Size size = GeoFiles.size(m.geo());
        assertEquals(19 / 16f, size.height(), 0.01);
        assertTrue(GeoFiles.isGeo(m.geo()));
    }
}
