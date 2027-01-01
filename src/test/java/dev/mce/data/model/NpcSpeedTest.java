package dev.mce.data.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

/** Speed of a character: usual 1, a multiplier of how fast it walks (D224). */
class NpcSpeedTest {
    private static JsonObject json(String extra) {
        return JsonParser.parseString("{\"name\":\"mce.story.name\",\"model\":{\"kind\":\"player\"}" + extra + "}")
                .getAsJsonObject();
    }

    private static NpcDef parse(String extra) {
        return NpcDef.CODEC.parse(JsonOps.INSTANCE, json(extra)).getOrThrow();
    }

    @Test
    void speedIsAUsualMultiplier() {
        assertEquals(NpcDef.USUAL_SPEED, parse("").speed());
        assertEquals(0.6, parse(",\"speed\":0.6").speed());
        assertTrue(
                NpcDef.CODEC
                        .parse(JsonOps.INSTANCE, json(",\"speed\":4"))
                        .error()
                        .isPresent(),
                "too fast");
    }

    @Test
    void anotherLookKeepsTheSpeed() {
        NpcDef d = parse(
                ",\"speed\":0.7,\"looks\":[{\"require\":{\"fn\":\"flag\",\"id\":\"demo:x\"},\"model\":{\"kind\":\"player\"},\"name\":\"mce.story.b\"}]");
        assertEquals(0.7, d.in(d.looks().get(0)).speed());
    }
}
