package dev.mce.runtime.story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.StoryRegistry;
import dev.mce.data.validate.ValidationReport;
import dev.mce.runtime.net.LangPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StoryLangSyncTest {
    private static StoryRegistry withLang(Map<String, Map<String, String>> lang) {
        return new StoryRegistry(
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                lang,
                ValidationReport.EMPTY,
                7);
    }

    @Test
    void playerLanguageOverridesEnglishPerKey() {
        StoryRegistry r = withLang(Map.of(
                "en_us", Map.of("a", "A", "b", "B"),
                "uk_ua", Map.of("a", "А")));
        List<LangPayload> parts = StoryLangSync.payloads(r, "uk_ua");
        assertEquals(1, parts.size());
        assertEquals(Map.of("a", "А", "b", "B"), parts.get(0).entries());
        assertEquals(7, parts.get(0).revision());
    }

    @Test
    void bigTablesAreChunked() {
        Map<String, String> en = new HashMap<>();
        for (int i = 0; i < 3000; i++) en.put("mce.story.big.key" + i, "x".repeat(40));
        List<LangPayload> parts = StoryLangSync.payloads(withLang(Map.of("en_us", en)), "en_us");
        assertTrue(parts.size() > 1, "expected several chunks");
        Map<String, String> merged = new HashMap<>();
        for (LangPayload p : parts) {
            assertEquals(parts.size(), p.chunks());
            merged.putAll(p.entries());
        }
        assertEquals(en, merged);
    }
}
