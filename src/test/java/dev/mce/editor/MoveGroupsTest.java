package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Every movement that comes with the mod can be found in the window of movements, and has a name (D145). */
class MoveGroupsTest {
    private static JsonObject json(String path) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/" + path)))
                .getAsJsonObject();
    }

    @Test
    void everyMovementIsInOneGroupAndHasAName() throws IOException {
        JsonObject ready = json("assets/mce/moves.json");
        List<String> in = new ArrayList<>();
        ready.asMap().values().forEach(g -> g.getAsJsonArray().forEach(id -> in.add(id.getAsString())));
        assertEquals(new HashSet<>(in).size(), in.size(), "in two groups");
        JsonObject en = json("assets/mce/lang/en_us.json"), uk = json("assets/mce/lang/uk_ua.json");
        for (File f : new File("src/main/resources/data/mce/mce/animations").listFiles()) {
            String id = f.getName().replace(".json", "");
            if (id.equals("none")) continue; // it has a button of its own
            assertTrue(in.remove(id), id + " is in no group: python -m tools.moves.names");
            assertTrue(en.has("mce.anim." + id) && uk.has("mce.anim." + id), id + " has no name");
        }
        assertEquals(List.of(), in, "groups name what is not there");
        for (String g : ready.keySet()) assertTrue(uk.has("mce.moves." + g), "the group " + g + " has no name");
    }

    @Test
    void ownOnesAndThoseOfModelsStandFirst() {
        JsonObject ready = JsonParser.parseString("{'go':['walk','gone'],'face':['smile']}").getAsJsonObject();
        MoveGroups g = MoveGroups.of(
                List.of(
                        new Suggest.Option("mce:walk", "walks"),
                        new Suggest.Option("story:walk", "walks, mine"),
                        new Suggest.Option("story:roar", "3D fox")),
                ready);
        assertEquals(List.of("all", "own", "model", "go"), List.copyOf(g.all().keySet()));
        assertEquals("story:walk", g.all().get("all").get(0).value());
        assertEquals("go", g.of("mce:walk"));
        assertEquals("go", g.forField("run"));
        assertEquals("all", g.forField("anim"));
        assertFalse(g.all().containsKey("face"), "an empty group is not shown");
    }

    @Test
    void aStepKeepsWhatAMovementIsLike() {
        Step.Gesture g = new Step.Gesture("story:roar", 46, true);
        assertEquals(g, Step.Gesture.of(g.with()));
        assertEquals("story:roar", g.anim());
        assertEquals("nod", Step.Gesture.of("nod").with());
        assertEquals("mce:hug", new Step.Gesture("hug", 60, false).anim());
    }
}
