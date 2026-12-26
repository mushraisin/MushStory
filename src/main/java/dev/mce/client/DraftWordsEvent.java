package dev.mce.client;

import java.util.Map;
import net.neoforged.bus.api.Event;

/** Posted on the game bus by the editor: words that are not saved yet; an empty map ends it. */
public final class DraftWordsEvent extends Event {
    private final Map<String, String> words;

    public DraftWordsEvent(Map<String, String> words) {
        this.words = words;
    }

    public Map<String, String> words() {
        return words;
    }
}
