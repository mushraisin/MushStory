package dev.mce.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** DoD §15: every player-facing key exists in en_us, uk_ua and ru_ru, and none is empty. */
class LangFilesTest {

    @Test
    void enAndUkHaveSameKeys() throws IOException {
        assertEquals(keys("en_us"), keys("uk_ua"));
        assertEquals(keys("en_us"), keys("ru_ru"));
    }

    /** What is put into a text while the game runs is the same in every language. */
    @Test
    void sameHoles() throws IOException {
        JsonObject en = load("en_us");
        for (String locale : new String[] {"uk_ua", "ru_ru"})
            load(locale).entrySet().forEach(e -> assertEquals(
                    holes(en.get(e.getKey()).getAsString()),
                    holes(e.getValue().getAsString()),
                    locale + ": " + e.getKey()));
    }

    private static java.util.List<String> holes(String text) {
        return java.util.regex.Pattern.compile("%(\\d+\\$)?[sd]")
                .matcher(text.replace("%%", ""))
                .results()
                .map(java.util.regex.MatchResult::group)
                .sorted()
                .toList();
    }

    @Test
    void noEmptyValues() throws IOException {
        for (String locale : new String[] {"en_us", "uk_ua", "ru_ru"}) {
            for (Map.Entry<String, JsonElement> e : load(locale).entrySet()) {
                assertFalse(e.getValue().getAsString().isBlank(), locale + ": " + e.getKey());
            }
        }
    }

    /** The game shows "Format error" for a lonely percent sign. */
    @Test
    void percentSignsAreDoubled() throws IOException {
        for (String locale : new String[] {"en_us", "uk_ua", "ru_ru"}) {
            load(locale).entrySet().forEach(e -> {
                String text = e.getValue().getAsString().replace("%%", "");
                assertFalse(text.matches("(?s).*%(?!(\\d+\\$)?[sd]).*"), locale + ": " + e.getKey());
            });
        }
    }

    private static Set<String> keys(String locale) throws IOException {
        return new TreeSet<>(load(locale).keySet());
    }

    private static JsonObject load(String locale) throws IOException {
        Path file = Path.of(System.getProperty("mce.mainResourcesDir"), "assets", "mce", "lang", locale + ".json");
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }
}
