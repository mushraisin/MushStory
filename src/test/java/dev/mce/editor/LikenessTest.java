package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A copy with other people, place and words (D124). */
class LikenessTest {
    private static DocTree scene() {
        DocTree t =
                new DocTree("scene", "demo:meet", JsonParser.parseString("""
                {"anchor":"mill","actors":[{"id":"a","npc":"demo:lyra"},{"id":"b","npc":"demo:marko"}],
                 "tracks":[{"type":"subtitle","keys":[{"t":0,"speaker":"demo:lyra","text":"mce.story.demo.meet.text1"},
                 {"t":9,"speaker":"demo:marko","text":"mce.story.demo.meet.text2"},{"t":19,"text":"mce.story.demo.meet.text1"}]}]}""").getAsJsonObject());
        t.text.put("mce.story.demo.meet.text1", "Hello");
        t.text.put("mce.story.demo.meet.text2", "Hi");
        return t;
    }

    @Test
    void knowsWhoAndWhere() {
        assertEquals(
                List.of("demo:lyra", "demo:marko"),
                Likeness.people(scene().doc, List.of("demo:marko", "demo:kai", "demo:lyra")));
        assertEquals(List.of("mill"), Likeness.places(scene().doc));
    }

    @Test
    void peopleMayChangePlaces() {
        DocTree from = scene();
        String before = from.doc.toString();
        DocTree made = Likeness.of(
                from,
                "own:second",
                Map.of("demo:lyra", "demo:marko", "demo:marko", "demo:lyra"),
                Map.of("mill", "bridge"),
                true);
        String s = made.doc.toString();
        assertEquals(before, from.doc.toString(), "the old one stays as it was");
        assertTrue(s.contains("\"id\":\"a\",\"npc\":\"demo:marko\""), s);
        assertTrue(s.contains("\"anchor\":\"bridge\""), s);
        assertFalse(s.contains("mce.story.demo"), "its own words: " + s);
        assertEquals(2, made.newKeys.size(), "one line said twice is still one");
        assertTrue(made.text.containsValue("Hello") && made.dirty);
    }

    @Test
    void linesMayWaitForTheirWords() {
        DocTree made = Likeness.of(scene(), "own:second", Map.of(), Map.of(), false);
        assertTrue(made.newKeys.stream().allMatch(k -> made.text.get(k).equals("...")), made.text.toString());
    }
}
