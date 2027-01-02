package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** What a form asks about a line that is clicked, for every line of all sample stories: no line may break the window. */
class EveryLineTest {
    private static final Map<String, String> KINDS = Map.ofEntries(
            Map.entry("scenes", "scene"),
            Map.entry("dialogues", "dialogue"),
            Map.entry("npcs", "npc"),
            Map.entry("quests", "quest"),
            Map.entry("notes", "note"),
            Map.entry("realms", "realm"),
            Map.entry("panels", "panel"),
            Map.entry("effects", "effect"),
            Map.entry("triggers", "trigger"),
            Map.entry("animations", "animation"),
            Map.entry("roles", "role"),
            Map.entry("folks", "folk"));

    private static final Suggest.Known KNOWN = kind -> List.of(new Suggest.Option("some:one", "One"));

    @Test
    void anyLineMayBeClicked() throws IOException {
        TreeSet<String> bad = new TreeSet<>();
        int[] n = {0, 0, 0};
        for (String root : List.of("examples", "selftest/pack/data", "src/test/resources/packs"))
            try (Stream<Path> all = Files.walk(Path.of(root))) {
                for (Path p : all.filter(f -> f.toString().endsWith(".json")).toList()) {
                    String kind = kind(p);
                    if (kind == null) continue;
                    var doc = JsonParser.parseString(Files.readString(p));
                    if (!doc.isJsonObject()) continue;
                    n[0]++;
                    DocTree tree = new DocTree(kind, "some:doc", doc.getAsJsonObject());
                    tree.known = KNOWN;
                    for (DocTree.Row r : tree.rows()) {
                        if (r.key() == null) n[1]++;
                        try {
                            ask(tree, r);
                            n[2]++;
                        } catch (LinkageError e) {
                            // names of items need the lists of the game, which are not here
                        } catch (RuntimeException e) {
                            bad.add(kind + " " + r.path().replaceAll("\\d+", "") + " " + e + " at " + e.getStackTrace()[0]);
                        }
                    }
                }
            }
        String much = n[0] + " documents, " + n[1] + " lines without a name, " + n[2] + " lines asked";
        assertTrue(n[0] > 100 && n[1] > 100 && n[2] > 5000, much);
        System.out.println(much);
        assertEquals("", String.join("\n", bad));
    }

    private static String kind(Path p) {
        for (Path part : p) if (KINDS.containsKey(part.toString())) return KINDS.get(part.toString());
        return null;
    }

    private static void ask(DocTree tree, DocTree.Row r) {
        Suggest.values(tree, r, KNOWN);
        Suggest.source(tree, r);
        Suggest.link(tree, r);
        Suggest.free(tree, r);
        Closed.of(tree, r);
        EditorText.field(tree, r);
        FormValues.seconds(r);
        FormValues.hour(r);
        Form.row(tree, r.path());
        if (r.value().isJsonObject() || !r.container()) Form.of(tree, r.path());
    }
}
