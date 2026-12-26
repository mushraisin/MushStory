package dev.mce.data.load;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.mce.data.model.QuestDef;
import dev.mce.data.validate.KnownIds;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** D202: a story made with a mod is played without it. */
class SwapsTest {
    /** Only things of the game itself are there. */
    private static final KnownIds GAME = new KnownIds() {
        public boolean item(ResourceLocation id) {
            return id.getNamespace().equals("minecraft");
        }

        public boolean entity(ResourceLocation id) {
            return item(id);
        }

        public boolean particle(ResourceLocation id) {
            return item(id);
        }
    };

    private static RawFile file(String story, String path, FileKind kind, String json) {
        return new RawFile(
                ResourceLocation.fromNamespaceAndPath(story, path),
                kind,
                RawFile.Origin.DATAPACK,
                "test",
                Optional.of(JsonParser.parseString(json.replace('\'', '"'))),
                Optional.empty());
    }

    private static RawFile project(String story, String swaps) {
        return file(
                story,
                "project",
                FileKind.PROJECT,
                "{'schemaVersion':1,'id':'" + story + ":project','title':'t','version':'1.0.0','swaps':" + swaps + "}");
    }

    private static final String QUEST =
            "{'schemaVersion':1,'title':'q','objectives':[{'id':'a','kind':'collect','text':'x','item':'create:wrench','count':1}]}";

    private static String wanted(KnownIds known, String story, RawFile... files) {
        var r = new StoryLoader(JsonMigrator.standard(), known).load(List.of(files), 1);
        QuestDef q = r.quests().get(ResourceLocation.fromNamespaceAndPath(story, "q"));
        assertTrue(q != null, () -> "did not load: " + r.report().issues());
        return ((QuestDef.Collect) q.objectives().getFirst()).item().toString();
    }

    @Test
    void anotherThingIsUsedOnlyWhileTheModIsAway() {
        String swaps = "[{'missing':'create:wrench','use':'minecraft:iron_axe'}]";
        RawFile[] files = {project("st", swaps), file("st", "q", FileKind.QUEST, QUEST)};
        assertTrue(wanted(GAME, "st", files).contains("minecraft:iron_axe"));
        assertTrue(wanted(KnownIds.ANY, "st", files).contains("create:wrench"));
    }

    @Test
    void anotherStoryIsLeftAlone() {
        String swaps = "[{'missing':'create:wrench','use':'minecraft:iron_axe'}]";
        assertTrue(wanted(GAME, "other", project("st", swaps), file("other", "q", FileKind.QUEST, QUEST))
                .contains("create:wrench"));
    }

    @Test
    void theStateOfABlockGoesWithIt() {
        RawFile p = project("st", "[{'missing':'create:shaft','use':'minecraft:chain'}]");
        JsonElement scene = JsonParser.parseString(
                "{\"a\":[\"create:shaft[axis=x]\",\"create:shaft\",\"create:shafts\"],\"create:shaft\":1}");
        RawFile f = file("st", "s", FileKind.SCENE, "{}");
        assertEquals(
                "{\"a\":[\"minecraft:chain\",\"minecraft:chain\",\"create:shafts\"],\"create:shaft\":1}",
                new Swaps(List.of(p), GAME).in(f, scene).toString());
    }
}
