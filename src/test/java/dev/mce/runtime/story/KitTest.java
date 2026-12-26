package dev.mce.runtime.story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.Action;
import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class KitTest {
    @Test
    void codesIgnoreCaseAndSpaces() {
        assertTrue(CodeLocks.same("Orest ", "OREST"));
        assertTrue(CodeLocks.same("0417", "0417"));
        assertFalse(CodeLocks.same("0417", "417"));
    }

    @Test
    void actionsInsideActionsKeepTheirPlaceInErrors() {
        String json = """
                {"type":"code","text":"mce.story.a.q","answer":"12",
                 "right":[{"type":"door","pos":[1,2,3],"anchor":"cellar"},{"type":"title","text":"mce.story.a.t"}]}""";
        Action a = Action.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                .getOrThrow();
        assertEquals(2, ((Action.Code) a).right().size());
        assertEquals(
                a,
                Action.CODEC
                        .parse(
                                JsonOps.INSTANCE,
                                Action.CODEC.encodeStart(JsonOps.INSTANCE, a).getOrThrow())
                        .getOrThrow());
        String bad = Action.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json.replace("[1,2,3]", "7")))
                .error()
                .orElseThrow()
                .message();
        assertTrue(bad.contains("right[0].pos"), bad);
    }

    @Test
    void foundNotesAreSavedInOrder() {
        NoteBook book = new NoteBook(() -> StoryRegistry.EMPTY);
        UUID p = new UUID(1, 2);
        String saved = "{\"" + p + "\":[\"a:second\",\"a:first\"],\"broken\":[]}";
        book.load(JsonParser.parseString(saved).getAsJsonObject());
        assertTrue(book.has(p, ResourceLocation.parse("a:first")));
        assertFalse(book.has(new UUID(3, 4), ResourceLocation.parse("a:first")));
        assertEquals("{\"" + p + "\":[\"a:second\",\"a:first\"]}", book.save().toString());
    }

    @Test
    void whatMayHappenHappensAsOftenAsItsShare() {
        List<Action.Chance> all =
                List.of(new Action.Chance(3, List.of(new Action.Message("a.b"))), new Action.Chance(1, List.of()));
        var random = net.minecraft.util.RandomSource.create(5);
        int first = 0;
        for (int i = 0; i < 4000; i++) if (!KitActions.pick(all, random).isEmpty()) first++;
        assertTrue(first > 2850 && first < 3150, "first " + first);
    }
}
