package dev.mce.runtime.authoring;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.load.FileKind;
import dev.mce.data.model.NpcDef;
import org.junit.jupiter.api.Test;

/** The editor always shows whether a character can be hurt, even when it is at its default. */
class EditorEncodeTest {
    private static JsonObject npc(String extra) {
        return JsonParser.parseString("{\"name\":\"mce.story.name\",\"model\":{\"kind\":\"player\"}" + extra + "}")
                .getAsJsonObject();
    }

    private static JsonObject shown(String extra) {
        NpcDef def = NpcDef.CODEC.parse(JsonOps.INSTANCE, npc(extra)).getOrThrow();
        return EditorService.encode(FileKind.NPC, def).getAsJsonObject();
    }

    @Test
    void invulnerabilityStaysVisibleAtItsDefault() {
        assertTrue(shown("").get("invulnerable").getAsBoolean(), "the default is hidden");
        assertFalse(shown(",\"invulnerable\":false").get("invulnerable").getAsBoolean());
        assertTrue(shown(",\"invulnerable\":true").get("invulnerable").getAsBoolean());
    }
}
