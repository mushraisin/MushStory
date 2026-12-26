package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class ThingCardTest {
    private static double size(String key) {
        return ThingCard.size(JsonParser.parseString(key).getAsJsonObject());
    }

    /** One number for all sides made the whole game fall when the thing was picked. */
    @Test
    void sizeIsOneNumberOrThree() {
        assertEquals(1, size("{\"t\":0}"));
        assertEquals(1.5, size("{\"t\":0,\"scale\":1.5}"));
        assertEquals(2, size("{\"t\":0,\"scale\":[2,2,2]}"));
    }
}
