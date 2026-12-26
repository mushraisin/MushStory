package dev.mce.client.look;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.mce.core.Look;
import dev.mce.core.Style;
import dev.mce.core.Style.Layer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Every style of the mod has all the parts, and every picture it names is there (D92). */
class StylesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/mce");
    private static final List<String> PARTS = List.of(
            "window",
            "panel",
            "panel_lit",
            "inset",
            "button",
            "button_lit",
            "button_picked",
            "button_off",
            "plate",
            "medal",
            "medal_small",
            "bar",
            "bar_ends");

    private static Style read(String id) throws IOException {
        Path file = ASSETS.resolve("look/styles/" + id + ".json");
        return Styles.parse(id, JsonParser.parseString(Files.readString(file)).getAsJsonObject());
    }

    @ParameterizedTest
    @ValueSource(strings = {"moth", "paper", "oak", "deepslate", "forest", "machine", "nether"})
    void hasAllPartsAndPictures(String id) throws IOException {
        Style s = read(id);
        List<String> gone = new ArrayList<>();
        for (String p : PARTS) if (s.part(p).isEmpty()) gone.add("no part " + p);
        s.parts().forEach((name, layers) -> {
            for (Layer l : layers) {
                String sprite = switch (l) {
                    case Layer.Nine n -> n.sprite();
                    case Layer.Row r -> r.sprite();
                    case Layer.Pic p -> p.sprite();
                    default -> null;
                };
                Style.Texture file = switch (l) {
                    case Layer.Tile t -> t.of();
                    case Layer.Strip t -> t.of();
                    case Layer.Pic p -> p.of();
                    default -> null;
                };
                if (sprite != null && !Files.exists(ASSETS.resolve("textures/gui/sprites/game/" + sprite + ".png")))
                    gone.add(name + ": " + sprite);
                if (file != null
                        && file.file().startsWith("mce:")
                        && !Files.exists(ASSETS.resolve(file.file().substring(4)))) gone.add(name + ": " + file.file());
            }
        });
        assertEquals(List.of(), gone);
    }

    /** Words are read on the panel of the style: light on dark or dark on light. */
    @ParameterizedTest
    @ValueSource(strings = {"moth", "paper", "oak", "deepslate", "forest", "machine", "nether"})
    void wordsStandOut(String id) throws IOException {
        Style s = read(id);
        double back = light(s.colors().get(Look.Tone.PANEL));
        for (Look.Tone t : List.of(Look.Tone.TEXT, Look.Tone.GOLD, Look.Tone.SOFT, Look.Tone.GREEN, Look.Tone.RED)) {
            double word = light(s.colors().getOrDefault(t, t.usual));
            double far = (Math.max(back, word) + 0.05) / (Math.min(back, word) + 0.05);
            assertTrue(far > 4, id + " " + t + ": " + far);
        }
    }

    @Test
    void whatIsMissingHasAUsualValue() {
        Style s = Styles.parse(
                "x",
                JsonParser.parseString("{\"parts\": {\"panel\": [{\"shade\": 3}]}}")
                        .getAsJsonObject());
        assertTrue(s.shadow());
        assertFalse(s.part("panel").isEmpty());
        assertTrue(s.part("window").isEmpty());
    }

    private static double light(int c) {
        return 0.2126 * linear(c >> 16 & 255) + 0.7152 * linear(c >> 8 & 255) + 0.0722 * linear(c & 255);
    }

    private static double linear(int v) {
        double x = v / 255.0;
        return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
    }
}
