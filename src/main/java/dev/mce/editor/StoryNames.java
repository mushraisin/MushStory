package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.language.I18n;

/** What the stories are called by their authors (D137); files know them by a short id of Latin letters. */
final class StoryNames {
    /** The story of somebody who has none yet. */
    static final String FIRST = "mystory";

    private final Map<String, String> names = new LinkedHashMap<>();
    /** Named here, and the server does not know yet. */
    private final Set<String> fresh = new HashSet<>();

    /** The server knows how the others are called. */
    void update(JsonObject answer) {
        if (!answer.has("stories")) return;
        answer.getAsJsonObject("stories").entrySet().forEach(e -> {
            if (!fresh.contains(e.getKey())) names.put(e.getKey(), e.getValue().getAsString());
        });
    }

    String words(String story) {
        String own = names.get(story);
        if (own != null) return own;
        return story.equals(FIRST) ? I18n.get("mce.editor.home.name.story") : DocWords.plain(story);
    }

    /** The id of a story by its name, or the name itself for a new one. */
    String find(String words) {
        for (var e : names.entrySet()) if (e.getValue().equalsIgnoreCase(words)) return e.getKey();
        return words.equals(words(FIRST)) ? FIRST : words;
    }

    void call(String story, String words) {
        if (words.isBlank() || words(story).equals(words)) return;
        names.put(story, words);
        fresh.add(story);
    }

    /** The name goes to the server with the first thing that is saved. */
    void put(String story, String locale, JsonObject text) {
        if (!fresh.remove(story)) return;
        if (!text.has(locale)) text.add(locale, new JsonObject());
        text.getAsJsonObject(locale).addProperty("mce.story." + story + ".called.story", names.get(story));
    }
}
