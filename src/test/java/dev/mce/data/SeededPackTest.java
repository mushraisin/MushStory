package dev.mce.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.validate.Issue;
import java.util.List;
import org.junit.jupiter.api.Test;

/** ROADMAP M2 acceptance: a hand-written pack with 5 seeded errors reports exactly those. */
class SeededPackTest {
    @Test
    void reportsTheFiveSeededErrors() {
        StoryRegistry r = TestPacks.load("seeded");
        List<Issue> errors = TestPacks.errors(r);
        String all = TestPacks.describe(errors);
        assertEquals(5, errors.size(), all);
        assertHas(errors, "dangling_ref", "dialogue seed:talk", "nodes[0].options[1].next", all);
        assertHas(errors, "unreachable_node", "dialogue seed:talk", "nodes[2]", all);
        assertHas(errors, "missing_key", "dialogue seed:talk", "nodes[1].text", all);
        assertHas(errors, "duplicate_id", "variables seed:variables", "variables[1].id", all);
        assertHas(errors, "decode", "trigger seed:gate", "require", all);
        assertTrue(r.report().hasErrors());
    }

    private static void assertHas(List<Issue> errors, String code, String file, String pathPrefix, String all) {
        assertTrue(
                errors.stream()
                        .anyMatch(i -> i.code().equals(code)
                                && i.file().equals(file)
                                && i.path().startsWith(pathPrefix)),
                () -> "expected " + code + " in " + file + " @ " + pathPrefix + "\n" + all);
    }
}
