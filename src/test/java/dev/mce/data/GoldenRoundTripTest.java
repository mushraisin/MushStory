package dev.mce.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.RawFile;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.VariableDecl;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Every file of the demo pack is a golden file: decode then encode must give back the same JSON
 * (without schemaVersion). The demo pack is written in canonical form (defaults omitted,
 * comparison shorthand), so this also pins the exporter rule.
 */
class GoldenRoundTripTest {
    private static final Map<FileKind, Codec<?>> CODECS = Map.ofEntries(
            Map.entry(FileKind.REALM, dev.mce.data.model.RealmDef.CODEC),
            Map.entry(FileKind.ROLE, dev.mce.data.model.RoleDef.CODEC),
            Map.entry(FileKind.FOLK, dev.mce.data.model.FolkDef.CODEC),
            Map.entry(FileKind.PANEL, dev.mce.data.model.PanelDef.CODEC),
            Map.entry(FileKind.NOTE, dev.mce.data.model.NoteDef.CODEC),
            Map.entry(FileKind.PROJECT, ProjectDef.CODEC),
            Map.entry(FileKind.VARIABLES, VariableDecl.File.CODEC),
            Map.entry(FileKind.DIALOGUE, DialogueDef.CODEC),
            Map.entry(FileKind.SCENE, SceneDef.CODEC),
            Map.entry(FileKind.NPC, NpcDef.CODEC),
            Map.entry(FileKind.QUEST, QuestDef.CODEC),
            Map.entry(FileKind.ANIMATION, AnimDef.CODEC),
            Map.entry(FileKind.TRIGGER, TriggerDef.CODEC),
            Map.entry(FileKind.EFFECT, dev.mce.data.model.EffectDef.CODEC));

    @TestFactory
    Stream<DynamicTest> everyDemoFileRoundTrips() {
        List<RawFile> files = TestPacks.files("demo").stream()
                .filter(f -> f.kind() != FileKind.LANG)
                .toList();
        assertEquals(
                CODECS.keySet().size() - 5, // these are in the other pack
                files.stream().map(RawFile::kind).distinct().count(),
                "every kind covered");
        return files.stream().map(f -> DynamicTest.dynamicTest(f.display(), () -> roundTrip(f)));
    }

    /** Worlds to choose, panels and notes; what is usual is not written down. */
    @TestFactory
    Stream<DynamicTest> everyFileOfTheWorldsRoundTrips() {
        return TestPacks.files("worlds").stream().map(f -> DynamicTest.dynamicTest(f.display(), () -> roundTrip(f)));
    }

    private static void roundTrip(RawFile f) {
        JsonObject input = f.json().orElseThrow().getAsJsonObject().deepCopy();
        input.remove("schemaVersion");
        assertEquals(input, roundTrip(CODECS.get(f.kind()), input));
    }

    private static <A> JsonElement roundTrip(Codec<A> codec, JsonElement json) {
        A value = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
        // compare what the exporter would write: floats print as their shortest form ("0.12")
        return JsonParser.parseString(
                codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow().toString());
    }
}
