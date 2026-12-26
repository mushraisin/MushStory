package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.editor.FilmBody.At;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A talk as something to look at (D185): who is where at which line. */
class TalkFilmTest {
    private static final String TALK = """
            {"entry": "a", "nodes": [
              {"id": "a", "type": "line", "speaker": "demo:kai", "text": "one", "next": "walk", "acts": [
                {"at": 2, "act": "look", "to": "demo:noor"}, {"at": 3, "act": "go", "pos": [6, 0, 4], "anchor": "yard"}]},
              {"id": "walk", "type": "act", "next": "ask", "acts": [
                {"act": "go", "who": "demo:noor", "to": "player"},
                {"act": "wait", "seconds": 1},
                {"act": "use", "who": "demo:kai", "pos": [9, 0, 9]},
                {"act": "come", "who": "demo:zuri", "pos": [0, 0, -3]},
                {"act": "face", "who": "demo:zuri", "mood": "happy"},
                {"act": "give", "who": "demo:zuri", "to": "demo:noor", "item": "minecraft:bread"}]},
              {"id": "ask", "type": "choice", "options": [
                {"text": "b", "next": "yes"}, {"text": "c", "next": "no"}]},
              {"id": "yes", "type": "line", "speaker": "demo:noor", "text": "two", "next": "end"},
              {"id": "no", "type": "act", "next": "end", "acts": [
                {"act": "leave", "who": "demo:kai", "pos": [20, 0, 9]}]},
              {"id": "end", "type": "end"}]}""";

    private final JsonObject doc = JsonParser.parseString(TALK).getAsJsonObject();
    private final DialogueGraph graph = new DialogueGraph(new DocTree("dialogue", "demo:a", doc));

    private static final TalkFilm.World WORLD = new TalkFilm.World() {
        @Override
        public At stands(String npc) {
            return switch (npc) {
                case "demo:kai" -> new At(new V3(3, 0, 0), 180);
                case "demo:noor" -> new At(new V3(3, 0, 5), -90);
                default -> null;
            };
        }

        @Override
        public V3 place(String anchor, V3 p) {
            return anchor.isEmpty() ? p : new V3(p.x() + 1, p.y(), p.z());
        }

        @Override
        public TalkFilm.Deed deed(V3 at, String how, V3 from) {
            return new TalkFilm.Deed(new V3(8, 0, 9), new At(new V3(9, 0.1, 9), 180), 0, "mce:sit_chair", true);
        }

        @Override
        public String words(String key) {
            return Map.of("one", "Come here and look at this", "two", "All right").getOrDefault(key, "");
        }

        @Override
        public AnimDef anim(String id) {
            return null;
        }
    };

    private TalkFilm.Film film(int picked, int way) {
        var ports = DialogueGraph.ports(graph.node(Math.max(0, picked)));
        return TalkFilm.of(doc, graph, picked, -1, way < 0 ? null : ports.get(way), WORLD);
    }

    private static SceneTimeline line(TalkFilm.Film f) {
        for (JsonElement t : f.scene().getAsJsonArray("tracks")) {
            int last = -1;
            for (JsonElement k : t.getAsJsonObject().getAsJsonArray("keys")) {
                int now = k.getAsJsonObject().get("t").getAsInt();
                assertTrue(now >= last, "in their order: " + t);
                last = now;
            }
        }
        return new SceneTimeline(
                SceneDef.CODEC.parse(JsonOps.INSTANCE, f.scene()).getOrThrow(), Map.of());
    }

    private static V3 at(TalkFilm.Film f, String who, int time) {
        return line(f).actor(who, time).orElseThrow().pos();
    }

    @Test
    void theWayLeadsThroughThePickedPart() {
        assertEquals(List.of(0, 1, 2, 3, 5), Route.of(graph, 0, null));
        assertEquals(List.of(0, 1, 2, 4, 5), Route.of(graph, 4, null));
        assertEquals(List.of(0, 1, 2, 4, 5), Route.of(graph, 2, DialogueGraph.ports(graph.node(2)).get(1)));
    }

    @Test
    void whoGoesIsThereAtTheEndOfIt() {
        var f = film(0, -1);
        var go = f.mark(0, -1, 1);
        assertTrue(f.mark(0, -1, 0).from() > 0, "at the second word, not before the first");
        assertTrue(go.from() > f.mark(0, -1, 0).from());
        assertEquals(3, at(f, "kai", go.from()).x(), 0.01);
        assertEquals(7, at(f, "kai", go.till()).x(), 0.01, "counted from the yard");
        assertEquals(4, at(f, "kai", go.till()).z(), 0.01);
    }

    @Test
    void oneAfterAnotherBetweenLines() {
        var f = film(1, -1);
        var near = at(f, "noor", f.mark(1, -1, 0).till());
        assertEquals(2.2, Math.hypot(near.x(), near.z()), 0.1, "comes up to the player");
        assertEquals(20, f.mark(1, -1, 1).till() - f.mark(1, -1, 1).from());
        assertEquals(f.mark(1, -1, 0).till(), f.mark(1, -1, 1).from());
        var sits = f.mark(1, -1, 2);
        assertEquals(9, at(f, "kai", sits.till()).x(), 0.01);
        assertEquals(0.1, at(f, "kai", sits.till()).y(), 0.01);
        assertEquals("mce:sit_chair", line(f).animations("kai", sits.till()).getFirst().getLast().anim().toString());
        var comes = f.mark(1, -1, 3);
        assertTrue(at(f, "zuri", comes.from() - 1).y() < -100, "not there before");
        assertEquals(-3, at(f, "zuri", comes.from()).z(), 0.01);
    }

    @Test
    void whoLeavesIsGoneAndTheOtherAnswerKeepsThem() {
        var f = film(4, -1);
        assertTrue(at(f, "kai", f.mark(4, -1, 0).till()).y() < -100);
        assertTrue(at(film(2, 0), "kai", film(2, 0).length() - 1).y() > -1);
        assertEquals("two", film(2, 0).scene().getAsJsonArray("tracks").asList().stream()
                .map(JsonElement::getAsJsonObject)
                .filter(t -> t.get("type").getAsString().equals("subtitle"))
                .map(t -> t.getAsJsonArray("keys").get(1).getAsJsonObject().get("text").getAsString())
                .findFirst()
                .orElseThrow());
    }

    @Test
    void knowsWhatGoesOnAtAMoment() {
        var f = film(0, -1);
        assertEquals(0, f.at(3).node());
        assertEquals(1, f.at(f.mark(1, -1, -1).from() + 1).node());
        assertEquals("demo:noor", f.npc("noor"));
        assertEquals("player", f.npc("player"));
        assertNotNull(f.mark(0, -1, 7), "one that is not there any more shows the line");
    }
}
