package dev.mce.data.load;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonMigratorTest {
    private static final JsonMigrator.Step V1_TO_V2 = new JsonMigrator.Step(FileKind.SCENE, 1, j -> {
        j.add("length", j.remove("duration"));
        return j;
    });
    private static final JsonMigrator.Step V2_TO_V3 = new JsonMigrator.Step(FileKind.SCENE, 2, j -> {
        j.addProperty("mode", "global");
        return j;
    });

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void chainRunsInOrderWithoutTouchingInput() {
        JsonMigrator m = new JsonMigrator(Map.of(FileKind.SCENE, 3), List.of(V2_TO_V3, V1_TO_V2));
        JsonObject in = json("{\"schemaVersion\":1,\"duration\":10}");
        JsonMigrator.Migrated out = m.migrate(FileKind.SCENE, in).getOrThrow();
        assertEquals(json("{\"schemaVersion\":3,\"length\":10,\"mode\":\"global\"}"), out.json());
        assertEquals(List.of(1, 2), out.applied());
        assertEquals(1, out.fromVersion());
        assertEquals(json("{\"schemaVersion\":1,\"duration\":10}"), in);
    }

    @Test
    void currentVersionPassesThrough() {
        JsonMigrator m = new JsonMigrator(Map.of(FileKind.SCENE, 3), List.of(V1_TO_V2, V2_TO_V3));
        assertEquals(
                List.of(),
                m.migrate(FileKind.SCENE, json("{\"schemaVersion\":3}"))
                        .getOrThrow()
                        .applied());
    }

    @Test
    void errors() {
        JsonMigrator m = new JsonMigrator(Map.of(FileKind.SCENE, 3), List.of(V2_TO_V3));
        assertTrue(m.migrate(FileKind.SCENE, json("{}")).isError(), "missing");
        assertTrue(m.migrate(FileKind.SCENE, json("{\"schemaVersion\":\"1\"}")).isError(), "string");
        assertTrue(m.migrate(FileKind.SCENE, json("{\"schemaVersion\":1.5}")).isError(), "fraction");
        assertTrue(m.migrate(FileKind.SCENE, json("{\"schemaVersion\":0}")).isError(), "too old");
        assertTrue(m.migrate(FileKind.SCENE, json("{\"schemaVersion\":4}")).isError(), "too new");
        assertTrue(m.migrate(FileKind.SCENE, json("{\"schemaVersion\":1}")).isError(), "gap in chain");
    }

    @Test
    void duplicateStepsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new JsonMigrator(Map.of(), List.of(V1_TO_V2, V1_TO_V2)));
    }

    @Test
    void everyOldVersionCanBeRead() {
        JsonMigrator m = JsonMigrator.standard();
        for (FileKind k : FileKind.values()) {
            if (!k.versioned()) continue;
            JsonObject old = new JsonObject();
            old.addProperty("schemaVersion", 1);
            assertEquals(
                    m.currentVersion(k),
                    m.migrate(k, old).getOrThrow().json().get("schemaVersion").getAsInt(),
                    k.label);
        }
    }
}
