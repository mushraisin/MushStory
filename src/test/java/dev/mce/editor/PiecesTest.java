package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.NoteDef;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.VariableDecl;
import dev.mce.data.validate.KnownIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Everything the editor offers must be accepted by the data format. */
class PiecesTest {
    private static final Suggest.Known NOTHING = what -> List.of();
    static final Map<String, Codec<?>> CODECS = Map.ofEntries(
            Map.entry("panel", dev.mce.data.model.PanelDef.CODEC),
            Map.entry("folk", dev.mce.data.model.FolkDef.CODEC),
            Map.entry("role", dev.mce.data.model.RoleDef.CODEC),
            Map.entry("realm", dev.mce.data.model.RealmDef.CODEC),
            Map.entry("note", NoteDef.CODEC),
            Map.entry("effect", dev.mce.data.model.EffectDef.CODEC),
            Map.entry("dialogue", DialogueDef.CODEC),
            Map.entry("npc", NpcDef.CODEC),
            Map.entry("animation", AnimDef.CODEC),
            Map.entry("quest", QuestDef.CODEC),
            Map.entry("scene", SceneDef.CODEC),
            Map.entry("trigger", TriggerDef.CODEC),
            Map.entry("variables", VariableDecl.File.CODEC),
            Map.entry("project", dev.mce.data.model.ProjectDef.CODEC));

    private int checked;
    /** All documents that were made; {@link CoverageTest} looks into each. */
    final List<DocTree> made = new ArrayList<>();

    private void valid(DocTree tree, String what) {
        var result = CODECS.get(tree.kind).parse(JsonOps.INSTANCE, tree.doc);
        assertTrue(result.error().isEmpty(), () -> what + ": " + result.error() + "\n" + tree.doc);
        checked++;
        made.add(tree);
    }

    private static DocTree copy(DocTree tree) {
        return new DocTree(tree.kind, tree.id, tree.doc.deepCopy());
    }

    private static DocTree.Row row(DocTree tree, String path) {
        tree.collapsed.clear();
        if (path.isEmpty()) return tree.root();
        return tree.rows().stream()
                .filter(r -> r.path().equals(path))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row " + path));
    }

    /** Adds every offered field of one row, each to a fresh copy of the document. */
    private void checkFields(DocTree tree, String path) {
        for (Piece p : Pieces.fields(tree, row(tree, path))) {
            DocTree copy = copy(tree);
            copy.put(row(copy, path), p.name(), Pieces.make(p, copy, NOTHING, null));
            valid(copy, tree.kind + " " + path + " + " + p.name());
        }
    }

    private void checkElements(DocTree tree, String list) {
        assertTrue(!Pieces.elements(tree, list).isEmpty(), list);
        for (Piece p : Pieces.elements(tree, list)) {
            DocTree copy = copy(tree);
            DocTree.Row r = row(copy, list);
            JsonArray a = r.value().getAsJsonArray();
            copy.add(r, Pieces.make(p, copy, NOTHING, a));
            valid(copy, list + " + " + p.name());
            if (a.get(a.size() - 1).isJsonObject()) checkFields(copy, list + "[" + (a.size() - 1) + "]");
        }
    }

    @Test
    void templatesAndEveryPieceMatchTheFormat() {
        for (String kind : CODECS.keySet()) {
            DocTree tree = Templates.fresh(kind, "demo:thing");
            valid(tree, kind);
            checkFields(tree, "");
        }
        checkElements(Templates.fresh("dialogue", "demo:a"), "nodes");
        DocTree anim = Templates.fresh("animation", "demo:a");
        anim.put(anim.root(), "events", new JsonArray());
        for (String list : new String[] {"keys", "events"}) checkElements(anim, list);
        checkElements(Templates.fresh("trigger", "demo:a"), "actions");
        checkElements(Templates.fresh("effect", "demo:a"), "layers");
        checkElements(Templates.fresh("note", "demo:a"), "pages");
        checkElements(Templates.fresh("variables", "demo:variables"), "variables");
        DocTree story = Templates.fresh("project", "demo:project");
        for (String list : new String[] {"chapters", "endings"}) {
            story.put(story.root(), list, new JsonArray());
            checkElements(story, list);
        }
        DocTree quest = Templates.fresh("quest", "demo:a");
        for (String list : new String[] {"rewards", "onComplete", "onFail"})
            quest.put(quest.root(), list, new JsonArray());
        for (String list : new String[] {"objectives", "rewards", "onComplete", "onFail"}) checkElements(quest, list);
        DocTree npc = Templates.fresh("npc", "demo:a");
        npc.put(npc.root(), "barks", new JsonArray());
        checkElements(npc, "barks");
        checkFields(npc, "model");
        npc.put(row(npc, "model"), "face", new JsonObject());
        checkFields(npc, "model.face");
        npc.doc.add("senses", new JsonObject());
        checkFields(npc, "senses");
        npc.put(row(npc, "senses"), "spot", new JsonObject());
        checkFields(npc, "senses.spot");

        DocTree scene = Templates.fresh("scene", "demo:a");
        checkElements(scene, "tracks");
        for (Piece p : ScenePieces.TRACKS) {
            DocTree one = copy(scene);
            one.add(row(one, "tracks"), Pieces.make(p, one, NOTHING, null));
            checkElements(one, "tracks[1].keys");
            checkFields(one, "tracks[1].keys[0]");
            if (one.doc.has("actors")) checkElements(one, "actors");
        }

        Piece event = ScenePieces.TRACKS.stream().filter(p -> p.name().equals("event")).findFirst().orElseThrow();
        DocTree played = Templates.fresh("scene", "demo:a");
        played.add(row(played, "tracks"), Pieces.make(event, played, NOTHING, null));
        SceneKeys.keys(played.doc, 1).remove(0);
        for (Piece p : ControlPieces.KEYS) {
            DocTree one = copy(played);
            one.add(row(one, "tracks[1].keys"), Pieces.make(p, one, NOTHING, null));
            valid(one, p.name());
            String at = "tracks[1].keys[0]";
            if (!p.name().startsWith("control")) continue;
            checkFields(one, at);
            checkElements(one, at + ".keys");
            if (p.name().equals("control_cursor")) {
                one.doc.add("props", new JsonArray());
                checkElements(one, "props");
                one.put(row(one, at + ".keys[0]"), "hover", new JsonArray());
                checkElements(one, at + ".keys[0].hover");
            }
            for (String out : new String[] {"then", "else"}) {
                one.put(row(one, at), out, new JsonObject());
                checkFields(one, at + "." + out);
            }
        }

        DocTree talk = Templates.fresh("dialogue", "demo:a");
        for (String type : new String[] {"choice", "branch"}) {
            Piece piece = NodePieces.ALL.stream()
                    .filter(p -> p.name().equals(type))
                    .findFirst()
                    .orElseThrow();
            talk.addNode(
                    Pieces.make(piece, talk, NOTHING, talk.doc.getAsJsonArray("nodes"))
                            .getAsJsonObject(),
                    null);
        }
        talk.put(row(talk, "nodes[2].options[0]"), "consequences", new JsonArray());
        for (String list : new String[] {"nodes[2].options", "nodes[2].options[0].consequences", "nodes[3].cases"})
            checkElements(talk, list);
        assertTrue(checked > 80, "only " + checked + " pieces were checked");
    }

    @Test
    void keysStayInTimeOrderAndTheSceneGrowsWithThem() {
        DocTree tree = Templates.fresh("scene", "demo:a");
        JsonObject s = tree.doc;
        int cam = SceneKeys.tracks(s).size();
        tree.add(row(tree, "tracks"), Pieces.make(ScenePieces.TRACKS.get(0), tree, NOTHING, null));
        for (int t : new int[] {60, 20}) {
            JsonObject k = SceneKeys.key(s, cam, 0).deepCopy();
            k.addProperty("t", t);
            SceneKeys.put(s, cam, k);
        }
        assertEquals(List.of(0, 20, 60), times(s, cam));
        assertEquals(2, SceneKeys.move(s, cam, 0, 500));
        assertEquals(List.of(20, 60, 500), times(s, cam));
        assertEquals(500, SceneKeys.duration(s));
        SceneKeys.duration(s, 10);
        assertEquals(500, SceneKeys.duration(s), "never shorter than its keys");
        for (int i = 0; i < 3; i++) SceneKeys.remove(s, cam, 0);
        assertEquals(cam, SceneKeys.tracks(s).size(), "an empty track goes away");
    }

    @Test
    void posingMakesKeysWhereNoneAre() {
        DocTree tree = Templates.fresh("animation", "demo:a");
        JsonObject a = tree.doc;
        PoseKeys.set(PoseKeys.need(a, 10), "rot", "right_arm", new dev.mce.data.model.V3(-45, 5.5, 10));
        assertEquals(1, PoseKeys.at(a, 10));
        assertEquals(4, PoseKeys.keys(a).size());
        PoseKeys.mirror(PoseKeys.key(a, 1));
        assertEquals(
                "{\"left_arm\":[-45,-5.5,-10]}", PoseKeys.key(a, 1).get("rot").toString());
        assertTrue(!PoseKeys.move(a, 1, 20), "two keys at one time");
        assertTrue(PoseKeys.move(a, 1, 60));
        assertEquals(60, PoseKeys.length(a), "the animation grows with its keys");
        valid(tree, "posed animation");
        while (PoseKeys.remove(a, 0)) {}
        assertEquals(1, PoseKeys.keys(a).size());
    }

    @Test
    void aRecordedWalkBecomesAFewKeys() {
        List<MotionTrack.Sample> walk = new ArrayList<>();
        for (int i = 0; i <= 100; i++) {
            // stands, goes ahead, turns round the corner over 180 degrees, goes back crouching
            double x = i < 20 ? 0 : i < 60 ? (i - 20) * 0.2 : 8 - Math.max(0, i - 70) * 0.1;
            float yaw = i < 60 ? 170 : i < 70 ? net.minecraft.util.Mth.wrapDegrees(170 + (i - 60) * 4) : -150;
            walk.add(new MotionTrack.Sample(
                    new dev.mce.data.model.V3(x, 0, 0),
                    yaw,
                    0,
                    i >= 70,
                    i == 10,
                    i < 30 ? MotionTrack.EMPTY : "minecraft:torch",
                    MotionTrack.EMPTY));
        }
        DocTree tree = Templates.fresh("scene", "demo:a");
        for (int again = 0; again < 2; again++) // the second take replaces the first
        MotionTrack.put(tree.doc, "player", 5, 106, MotionTrack.keys(walk, "player", 5));
        valid(tree, "recorded walk");
        int track = SceneKeys.find(tree.doc, "actor");
        List<Integer> times = times(tree.doc, track);
        assertTrue(times.containsAll(List.of(5, 25, 65, 75, 105)), times.toString());
        assertTrue(times.size() <= 8, times.toString());
        JsonObject last = SceneKeys.key(tree.doc, track, times.size() - 1);
        assertEquals(210, last.getAsJsonArray("rot").get(1).getAsInt(), "the turn goes on, not back");
        assertEquals("mce:sneak", last.get("gait").getAsString());
        assertEquals(List.of(15), times(tree.doc, SceneKeys.find(tree.doc, "anim")));
        assertEquals(List.of(35), times(tree.doc, SceneKeys.find(tree.doc, "event")));
    }

    private static List<Integer> times(JsonObject scene, int track) {
        List<Integer> out = new ArrayList<>();
        SceneKeys.keys(scene, track).forEach(k -> out.add(SceneKeys.number(k.getAsJsonObject(), "t")));
        return out;
    }

    @Test
    void positionsAreOneLineAndUndoKeepsTheDocument() {
        DocTree tree = Templates.fresh("scene", "demo:a");
        History history = new History();
        tree.add(row(tree, "tracks"), Pieces.make(ScenePieces.TRACKS.get(0), tree, NOTHING, null));
        history.remember(tree);
        DocTree.Row pos = row(tree, "tracks[1].keys[0].pos");
        assertEquals("-4, 2.5, 0", tree.editText(pos));
        tree.set(pos, "1 2,  -3.5");
        assertEquals("1, 2, -3.5", tree.editText(row(tree, "tracks[1].keys[0].pos")));
        JsonObject same = tree.doc;
        assertTrue(history.undo(tree));
        assertTrue(same == tree.doc);
        assertEquals("-4, 2.5, 0", tree.editText(row(tree, "tracks[1].keys[0].pos")));
    }

    @Test
    void cameraKeyPutsTheViewBackWhereItWasTaken() {
        var frame = new dev.mce.runtime.timeline.AnchorFrame(100, 64, -20, 90);
        var eye = new dev.mce.data.model.V3(103.5, 66, -24.25);
        JsonObject k = SceneKeys.camera(5, frame, eye, 12, 725);
        var pos = k.getAsJsonArray("pos");
        var back = frame.toWorld(new dev.mce.data.model.V3(
                pos.get(0).getAsDouble(), pos.get(1).getAsDouble(), pos.get(2).getAsDouble()));
        assertEquals(eye.x(), back.x(), 0.01);
        assertEquals(eye.z(), back.z(), 0.01);
        assertEquals(5, frame.toWorldYaw(k.getAsJsonArray("rot").get(1).getAsFloat()) % 360, 0.01);
    }

    @Test
    void recipesHaveNoProblemsAfterEveryStep() {
        for (String name : Recipe.ALL) {
            Recipe.load(name).icon(); // a wrong name would close the game
            List<RawFile> files = new ArrayList<>();
            JsonObject lang = new JsonObject();
            for (DocTree t : Recipe.load(name).documents("mystory:mine", w -> "words " + w)) {
                ResourceLocation id = ResourceLocation.parse(t.id);
                FileKind kind = FileKind.valueOf(t.kind.toUpperCase(Locale.ROOT));
                JsonObject doc = t.doc.deepCopy();
                doc.addProperty("schemaVersion", kind == FileKind.NPC ? 2 : 1);
                t.text.forEach(lang::addProperty);
                files.removeIf(f -> f.kind() == FileKind.LANG || f.id().equals(id) && f.kind() == kind);
                files.add(file(id, kind, doc));
                files.add(file(ResourceLocation.parse("mystory:en_us"), FileKind.LANG, lang.deepCopy()));
                var report = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY)
                        .load(files, 0)
                        .report();
                assertEquals(List.of(), report.issues(), name + " " + t.kind);
                assertTrue(!doc.toString().contains("NS:") && !doc.toString().contains("\"@"), t.id);
            }
        }
    }

    private static RawFile file(ResourceLocation id, FileKind kind, JsonObject json) {
        return new RawFile(id, kind, RawFile.Origin.WORKSPACE, "test", Optional.of(json), Optional.empty());
    }

    @Test
    void aTypedNameBecomesAVariable() {
        assertEquals("demo:tayemnyy_klyuch", NewVariable.id(" Таємний ключ ", "demo"));
        assertEquals("other:rings", NewVariable.id("other:Rings", "demo"));
        assertNull(NewVariable.id("!?", "demo"));
        DocTree trigger = Templates.fresh("trigger", "demo:a");
        trigger.doc.add(
                "require",
                com.google.gson.JsonParser.parseString(
                        "{\"op\":\">=\",\"args\":[{\"fn\":\"var\",\"id\":\"demo:a\"},3]}"));
        assertEquals("int", NewVariable.type(trigger, Form.row(trigger, "require.args[0].id")));
        trigger.doc.add("require", com.google.gson.JsonParser.parseString("{\"fn\":\"flag\",\"id\":\"demo:a\"}"));
        assertEquals("bool", NewVariable.type(trigger, Form.row(trigger, "require.id")));
    }

    @Test
    void suggestionsFollowTheMeaningOfTheLine() {
        DocTree talk = Templates.fresh("dialogue", "demo:a");
        List<String> targets = Suggest.values(talk, row(talk, "nodes[0].next"), NOTHING).stream()
                .map(Suggest.Option::value)
                .toList();
        assertEquals(List.of("hello", "end"), targets);
        DocTree npc = Templates.fresh("npc", "demo:a");
        npc.put(npc.root(), "dialogue", new JsonPrimitive("demo:a"));
        assertEquals(new Suggest.Link("dialogue", "demo:a"), Suggest.link(npc, row(npc, "dialogue")));
        assertNull(Suggest.link(npc, row(npc, "nameplate")));
        assertEquals(3, Suggest.values(npc, row(npc, "nameplate"), NOTHING).size());
    }
}
