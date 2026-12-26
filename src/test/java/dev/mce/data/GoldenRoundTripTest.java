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
    private static final Map<FileKind, Codec<?>> CODECS = Map.of(
            FileKind.PROJECT, ProjectDef.CODEC,
            FileKind.VARIABLES, VariableDecl.File.CODEC,
            FileKind.DIALOGUE, DialogueDef.CODEC,
            FileKind.SCENE, SceneDef.CODEC,
            FileKind.NPC, NpcDef.CODEC,
            FileKind.QUEST, QuestDef.CODEC,
            FileKind.ANIMATION, AnimDef.CODEC,
            FileKind.TRIGGER, TriggerDef.CODEC,
            FileKind.EFFECT, dev.mce.data.model.EffectDef.CODEC);

    @TestFactory
    Stream<DynamicTest> everyDemoFileRoundTrips() {
        List<RawFile> files = TestPacks.files("demo").stream()
                .filter(f -> f.kind() != FileKind.LANG)
                .toList();
        assertEquals(
                CODECS.keySet().size(),
                files.stream().map(RawFile::kind).distinct().count(),
                "every kind covered");
        return files.stream().map(f -> DynamicTest.dynamicTest(f.display(), () -> roundTrip(f)));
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
