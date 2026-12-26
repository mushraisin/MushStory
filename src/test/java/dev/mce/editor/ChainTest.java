package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TriggerDef;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What leads to what is written so that the game understands it (D137). */
class ChainTest {
    private static final Map<String, Codec<?>> CODECS = Map.of(
            "trigger", TriggerDef.CODEC,
            "dialogue", DialogueDef.CODEC,
            "scene", SceneDef.CODEC,
            "quest", QuestDef.CODEC,
            "npc", NpcDef.CODEC);

    private static JsonObject fresh(String kind) {
        return Templates.document(kind, "a", "one", (f, t) -> "mce.story.a.one." + f.toLowerCase() + "1");
    }

    private static void read(String kind, JsonObject doc) {
        CODECS.get(kind).parse(JsonOps.INSTANCE, doc).getOrThrow(e -> new AssertionError(e + "\n" + doc));
    }

    @Test
    void everyKindLeadsToAllItOffers() {
        for (String from : CODECS.keySet())
            for (String made : Chain.after(from)) {
                String to = made.equals("play") ? "dialogue" : made; // the gameplay is a script like a talk
                if (Chain.waits(from, to)) continue;
                JsonObject doc = fresh(from);
                Chain.link(from, doc, to, "a:two");
                read(from, doc);
                assertTrue(doc.toString().contains("a:two"), from + " to " + to);
                if (from.equals("npc")) continue;
                Chain.link(from, doc, to, "a:three"); // and one more
                read(from, doc);
            }
    }

    @Test
    void anEventWaitsForTheQuest() {
        JsonObject doc = fresh("trigger");
        doc.add("require", Chain.condition("a:two"));
        read("trigger", doc);
    }

    @Test
    void aTalkGoesThroughTheNewNodeToItsEnd() {
        JsonObject doc = fresh("dialogue");
        Chain.link("dialogue", doc, "quest", "a:two");
        var nodes = doc.getAsJsonArray("nodes");
        assertEquals("then", nodes.get(0).getAsJsonObject().get("next").getAsString());
        JsonObject made = nodes.get(2).getAsJsonObject();
        assertEquals(
                List.of("quest", "end"),
                List.of(made.get("type").getAsString(), made.get("next").getAsString()));
    }

    @Test
    void everyEventOfTheListCanBeSaved() {
        for (String when : TriggerPieces.WHEN.split(" ")) {
            DocTree tree = new DocTree("trigger", "a:one", fresh("trigger"));
            tree.doc.addProperty("when", when);
            TriggerPieces.fit(tree);
            if (when.equals("fact"))
                tree.doc.add("require", JsonParser.parseString("{\"fn\":\"flag\",\"id\":\"a:f\"}"));
            read("trigger", tree.doc);
        }
    }
}
