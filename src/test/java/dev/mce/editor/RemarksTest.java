package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.runtime.timeline.SceneClock;
import dev.mce.runtime.timeline.SceneTimeline;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Remarks about a scene, and a scene from its middle (D125). */
class RemarksTest {
    private static SceneTimeline line(String json) {
        var read = SceneDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
        return new SceneTimeline(read.getOrThrow(AssertionError::new), Map.of());
    }

    private static List<String> found(SceneTimeline line, boolean placed) {
        return Remarks.of(line, k -> k.contains("empty") ? "..." : "x".repeat(60), n -> n, a -> placed, v -> v.y() < 0)
                .stream()
                .map(Remarks.Remark::what)
                .toList();
    }

    @Test
    void seesWhatDoesNotGoAsWritten() throws Exception {
        String all = Files.readString(Path.of("selftest/pack/data/gallery/mce/scenes/doubts.json"))
                .replace("\"schemaVersion\": 1,", "");
        var found = found(line(all), false);
        for (String what : List.of("place", "short", "empty", "fast", "far", "round"))
            assertTrue(found.contains(what), what + " is not in " + found);
        assertTrue(!found(line(all), true).contains("place"));
    }

    @Test
    void saysNothingAboutScenesThatAreRight() throws Exception {
        String ok = """
                {"duration":200,"actors":[{"id":"a","npc":"demo:a"}],"tracks":[
                 {"type":"actor","target":"a","keys":[{"t":0,"pos":[4,0,0]},{"t":60,"pos":[8,0,0]},{"t":62,"pos":[90,0,0]}]},
                 {"type":"subtitle","keys":[{"t":0,"text":"k","ticks":80}]},
                 {"type":"event","keys":[{"t":10,"action":"touch","actor":"a","pos":[4.9,1.2,0],"ticks":20}]}]}""";
        assertEquals(List.of(), found(line(ok), true));
    }

    @Test
    void seesWhatIsJumpedOver() {
        String s = """
                {"duration":200,"tracks":[{"type":"event","keys":[{"t":10,"action":"jump","to":"end"},
                 {"t":50,"action":"flash","color":"#FFFFFF","ticks":4},{"t":100,"action":"checkpoint","name":"end"}]}]}""";
        assertEquals(List.of("over"), found(line(s), true));
    }

    @Test
    void beginsInTheMiddle() {
        SceneClock c = new SceneClock(line("""
                {"duration":200,"tracks":[{"type":"event","keys":[{"t":10,"action":"checkpoint","name":"a"},
                 {"t":100,"action":"checkpoint","name":"b"},{"t":101,"action":"checkpoint","name":"c"}]}]}"""));
        assertEquals(
                List.of(10, 100), c.begin(100).stream().map(f -> f.key().t()).toList());
        assertEquals(100, c.tick());
        c.advance();
        assertEquals(List.of(), c.jump(150));
        assertEquals(150, c.tick());
    }
}
