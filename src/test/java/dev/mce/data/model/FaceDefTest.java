package dev.mce.data.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class FaceDefTest {
    private static FaceDef migrated(String face) {
        JsonObject npc = JsonParser.parseString("{\"model\": {\"kind\": \"player\", \"face\": " + face + "}}")
                .getAsJsonObject();
        return FaceDef.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        FaceDef.fromVersion1(npc).getAsJsonObject("model").get("face"))
                .getOrThrow();
    }

    @Test
    void oldFacesKeepTheirMeaning() {
        FaceDef f = migrated("{\"mouth\": false, \"eyes\": [0, 3, 2, 1], \"lips\": 5}");
        assertTrue(f.eyes() && f.brows() && !f.mouth());
        assertEquals(new FaceDef.Box(6, 3, 2, 1), f.marks().eyes().orElseThrow().get(1));
        assertEquals(
                new FaceDef.Box(3, 5, 2, 1), f.marks().mouth().orElseThrow().get(0));
        FaceDef still = migrated("{\"animate\": false}");
        assertFalse(still.eyes() || still.brows() || still.mouth());
    }

    @Test
    void placesStayInsideTheFace() {
        assertTrue(FaceDef.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{\"marks\": {\"mouth\": [[7, 6, 2, 1]]}}"))
                .isError());
    }
}
