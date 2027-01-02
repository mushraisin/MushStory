package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Whatever the format can do can be done in the editor, and has a name there (D55). */
class CoverageTest {
    private static final Pattern FIELDS = Pattern.compile("known here: ([\\w ]+)");
    private static final Pattern TYPES = Pattern.compile("known: ([\\w ,]+)");

    /** What only the engine needs, or has a tool of its own instead of a line in a form. */
    private static final Set<String> ELSEWHERE = Set.of(
            "objective:think optional", // a thought is no goal
            "objective:think hidden",
            "objective:think marker",
            "action type step_done", // the game writes it by itself while a step is waited for
            "node type start", // a talk begins with its first part, nothing else is needed
            "doc:project mce",
            "doc:project defaultLocale",
            "doc:project curves",
            "doc:animation binds", // the ties of the animation editor
            "trigger shape sphere", // the shape is picked by its name, that of an action is shown in the world
            "trigger actions[].shape sphere",
            "dialogue nodes[].options[].consequences[].shape sphere",
            "quest onComplete[].shape sphere",
            "quest onFail[].shape sphere",
            "npc model kind geckolib", // and so is the model
            "dialogue model kind geckolib",
            "quest model kind geckolib",
            "trigger model kind geckolib",
            "key:audio levels", // points on the wave in the scale of a scene, see SoundLine
            "key:filter color", // only when the look is "own colour", see ControlPieces.fits
            "action:filter color",
            "model face", // the face is drawn on the skin in FaceScreen
            "face eyes",
            "face brows",
            "face mouth",
            "face marks",
            "face colors");

    /** The format has them, but the game does not play them yet: offering them would only mislead. */
    private static final Set<String> UNPLAYED = Set.of();

    private static final Map<String, Set<String>> known = new TreeMap<>(), reached = new TreeMap<>();
    private static final Map<String, Set<String>> types = new TreeMap<>(), offered = new TreeMap<>();
    private static JsonObject words;

    @BeforeAll
    static void look() throws IOException {
        words = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/mce/lang/en_us.json")))
                .getAsJsonObject();
        PiecesTest pieces = new PiecesTest();
        pieces.templatesAndEveryPieceMatchTheFormat();
        Set<String> done = new HashSet<>();
        for (DocTree tree : pieces.made) into(tree, "", tree.doc, done);
    }

    private static void into(DocTree tree, String path, JsonElement e, Set<String> done) {
        if (e.isJsonArray()) {
            for (int i = 0; i < e.getAsJsonArray().size(); i++)
                into(tree, path + "[" + i + "]", e.getAsJsonArray().get(i), done);
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        for (String k : List.copyOf(o.keySet())) into(tree, path.isEmpty() ? k : path + "." + k, o.get(k), done);
        String context = Pieces.context(tree, path, o);
        if (context.isEmpty()) context = tree.kind + " " + path.replaceAll("\\[\\d+]", "[]");
        if (!done.add(context + o.keySet())) return;
        o.addProperty("zzz", 1);
        Matcher m = FIELDS.matcher(errors(tree));
        o.remove("zzz");
        if (m.find()) {
            add(known, context, List.of(m.group(1).split(" ")));
            add(reached, context, o.keySet());
            add(
                    reached,
                    context,
                    Pieces.fields(tree, Form.row(tree, path)).stream()
                            .map(Piece::name)
                            .toList());
        }
        for (String key : new String[] {"type", "kind", "action"}) {
            if (!o.has(key) || !o.get(key).isJsonPrimitive()) continue;
            JsonElement was = o.get(key);
            boolean same = context.startsWith("action:") || context.startsWith("node:"); // one format in every list
            String list = same
                    ? context.substring(0, context.indexOf(':')) + " " + key
                    : tree.kind + " " + path.replaceAll("\\[\\d+]", "").replaceAll(".*\\.", "") + " " + key;
            o.addProperty(key, "zzz");
            Matcher t = TYPES.matcher(errors(tree));
            o.add(key, was);
            add(offered, list, List.of(was.getAsString()));
            if (t.find()) add(types, list, List.of(t.group(1).strip().split("[ ,]+")));
        }
    }

    private static String errors(DocTree tree) {
        return PiecesTest.CODECS
                .get(tree.kind)
                .parse(JsonOps.INSTANCE, tree.doc)
                .error()
                .map(x -> x.message())
                .orElse("");
    }

    private static void add(Map<String, Set<String>> to, String key, Iterable<String> all) {
        all.forEach(to.computeIfAbsent(key, k -> new TreeSet<>())::add);
    }

    private static Set<String> missing(Map<String, Set<String>> all, Map<String, Set<String>> from) {
        Set<String> out = new TreeSet<>();
        all.forEach((k, set) -> set.forEach(x -> {
            if (!from.getOrDefault(k, Set.of()).contains(x)
                    && !ELSEWHERE.contains(k + " " + x)
                    && !UNPLAYED.contains(k + " " + x)) out.add(k + " " + x);
        }));
        out.removeIf(x -> x.endsWith(" schemaVersion") || x.endsWith(" editor"));
        return out;
    }

    @Test
    void everyFieldCanBeSet() {
        assertTrue(known.size() > 60, "only " + known.keySet());
        assertEquals("", String.join("\n", missing(known, reached)));
    }

    @Test
    void everyKindIsOffered() {
        assertTrue(types.size() > 4, "only " + types.keySet());
        assertEquals("", String.join("\n", missing(types, offered)));
    }

    @Test
    void everyFieldHasAName() {
        Set<String> out = new TreeSet<>();
        reached.forEach((context, fields) -> fields.forEach(f -> {
            boolean told = Set.of(
                            "type", "kind", "fn", "id", "schemaVersion", "editor", "t", "action", "keys", "args", "op")
                    .contains(f);
            if (!told && !ELSEWHERE.contains(context + " " + f) && FormWords.key(context, f, words::has) == null)
                out.add(context + " " + f);
        }));
        assertEquals("", String.join("\n", out));
    }
}
