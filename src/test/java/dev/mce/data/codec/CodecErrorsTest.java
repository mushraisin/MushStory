package dev.mce.data.codec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.SceneDef;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodecErrorsTest {
    private static List<ErrorPaths.Entry> dialogueErrors(String json) {
        var r = DialogueDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
        assertTrue(r.isError(), "expected an error for " + json);
        return ErrorPaths.parse(r.error().orElseThrow().message());
    }

    @Test
    void unknownFieldIsAnErrorWithPath() {
        var errors = dialogueErrors("{\"entry\":\"a\",\"nodes\":[{\"id\":\"a\",\"type\":\"end\",\"colour\":1}]}");
        assertEquals(1, errors.size(), errors::toString);
        assertEquals("nodes[0].colour", errors.get(0).path());
        assertEquals("unknown field, known here: ending id type", errors.get(0).message());
    }

    @Test
    void missingRequiredFieldNamesTheField() {
        var errors = dialogueErrors("{\"entry\":\"a\",\"nodes\":[{\"id\":\"a\",\"type\":\"line\",\"next\":\"a\"}]}");
        assertTrue(errors.stream().anyMatch(e -> e.path().equals("nodes[0].text")), errors::toString);
    }

    @Test
    void unknownNodeTypeIsReported() {
        var errors = dialogueErrors("{\"entry\":\"a\",\"nodes\":[{\"id\":\"a\",\"type\":\"dance\"}]}");
        assertTrue(errors.get(0).path().startsWith("nodes[0]"), errors::toString);
    }

    @Test
    void nestedPathsReachTrackKeys() {
        var r = SceneDef.CODEC.parse(
                JsonOps.INSTANCE,
                JsonParser.parseString(
                        "{\"duration\":20,\"tracks\":[{\"type\":\"camera\",\"keys\":[{\"t\":0,\"fov\":500}]}]}"));
        var errors = ErrorPaths.parse(r.error().orElseThrow().message());
        assertTrue(errors.stream().anyMatch(e -> e.path().startsWith("tracks[0].keys[0].fov")), errors::toString);
    }

    @Test
    void legacyTrackTypeIsAccepted() {
        var r = SceneDef.CODEC.parse(
                JsonOps.INSTANCE,
                JsonParser.parseString(
                        "{\"duration\":20,\"tracks\":[{\"type\":\"actor:lyra\",\"keys\":[{\"t\":0,\"pos\":[0,0,0]}]}]}"));
        assertTrue(r.isSuccess(), () -> r.error().orElseThrow().message());
        var out = SceneDef.CODEC.encodeStart(JsonOps.INSTANCE, r.getOrThrow()).getOrThrow();
        assertEquals(
                "lyra",
                out.getAsJsonObject()
                        .getAsJsonArray("tracks")
                        .get(0)
                        .getAsJsonObject()
                        .get("target")
                        .getAsString());
    }
}
