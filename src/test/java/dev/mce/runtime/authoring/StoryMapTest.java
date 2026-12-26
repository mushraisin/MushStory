package dev.mce.runtime.authoring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StoryMapTest {
    private final Map<String, Map<String, JsonElement>> docs = new LinkedHashMap<>();

    private void doc(String kind, String id, String json) {
        docs.computeIfAbsent(kind, k -> new LinkedHashMap<>()).put(id, JsonParser.parseString(json.replace('\'', '"')));
    }

    private List<String> links() {
        return new StoryMap(docs)
                .links().stream()
                        .map(l -> l.from() + (l.needs() ? " ? " : " > ") + l.to() + " " + l.through())
                        .sorted()
                        .toList();
    }

    @Test
    void startsAndQuestionsBecomeLinks() {
        doc("project", "a:main", "{'start':{'scene':'a:intro'}}");
        doc("scene", "a:intro", "{'tracks':[{'keys':[{'action':'dialogue','dialogue':'a:talk'}]}]}");
        doc(
                "dialogue",
                "a:talk",
                "{'nodes':[{'id':'scene','type':'set','var':'a:met','value':true,'next':'b'},"
                        + "{'id':'b','type':'quest','quest':'a:find','action':'start','next':'scene'}]}");
        doc("npc", "a:sam", "{'dialogue':'a:talk'}");
        doc(
                "quest",
                "a:find",
                "{'giver':'a:sam','next':'a:gone','objectives':[{'kind':'flag','when':{'fn':'flag','id':'a:met'}}]}");
        doc("trigger", "a:door", "{'require':{'fn':'quest_state','id':'a:find','is':'done'},'actions':[]}");
        assertEquals(
                List.of(
                        "dialogue a:talk > quest a:find []",
                        "dialogue a:talk ? quest a:find [a:met]",
                        "npc a:sam > dialogue a:talk []",
                        "npc a:sam > quest a:find []",
                        "project a:main > scene a:intro []",
                        "quest a:find ? trigger a:door []",
                        "scene a:intro > dialogue a:talk []"),
                links());
    }

    @Test
    void aChapterLeadsToWhatItBeginsWith() {
        doc("project", "a:project", "{'chapters':[{'id':'two','title':'t','entry':{'scene':'a:cave'}}]}");
        doc("scene", "a:cave", "{}");
        doc("trigger", "a:door", "{'actions':[{'type':'chapter','chapter':'a:two'}]}");
        doc("npc", "a:sam", "{'seenIf':{'fn':'reached','id':'a:two'}}");
        assertEquals(
                List.of(
                        "project a:project > scene a:cave []",
                        "trigger a:door > scene a:cave [a:two]",
                        "trigger a:door ? npc a:sam [a:two]"),
                links());
    }

    @Test
    void comparingAVariableIsAQuestionAndNotAChange() {
        doc("dialogue", "a:end", "{'nodes':[{'type':'set','var':'a:ending','value':'good'}]}");
        doc("scene", "a:last", "{'x':{'not':{'var':'a:ending','op':'==','value':'none'}}}");
        assertEquals(List.of("dialogue a:end ? scene a:last [a:ending]"), links());
        assertTrue(new StoryMap(Map.of()).links().isEmpty());
    }
}
