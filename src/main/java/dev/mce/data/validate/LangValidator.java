package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import java.util.Map;

/**
 * Text checks (D2): every key used by a namespace must exist in its default locale (error) and
 * in every other locale that has a table (warning "untranslated").
 */
final class LangValidator {
    private final StoryRegistry reg;
    private final IssueSink sink;
    private final Map<String, Map<String, Checks.Use>> keys;
    private final Map<String, String> defaultLocales;

    LangValidator(
            StoryRegistry reg,
            IssueSink sink,
            Map<String, Map<String, Checks.Use>> keys,
            Map<String, String> defaultLocales) {
        this.reg = reg;
        this.sink = sink;
        this.keys = keys;
        this.defaultLocales = defaultLocales;
    }

    void run() {
        keys.forEach((ns, used) -> {
            String def = defaultLocales.getOrDefault(ns, "en_us");
            used.forEach((key, use) -> {
                IssueSink.FileScope f = sink.file(use.file());
                if (!reg.lang().getOrDefault(def, Map.of()).containsKey(key)) {
                    f.error(use.path(), "missing_key", "text key " + key + " is missing in " + def);
                    return;
                }
                reg.lang().forEach((locale, table) -> {
                    if (!locale.equals(def) && !table.containsKey(key)) {
                        f.warn(use.path(), "untranslated", key + " has no " + locale + " text");
                    }
                });
            });
        });
    }
}
