package dev.mce.client.text;

import dev.mce.data.expr.Slots;
import dev.mce.runtime.net.LangPayload;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.resources.language.I18n;

/**
 * Story text table received from the server (D2). Lookup order: server table (player language
 * over en_us) → vanilla language (non-story keys) → the key itself. Client main thread only.
 */
public final class StoryLocale {
    private Map<String, String> table = Map.of();
    private Map<String, String> draft = Map.of();
    private final Map<String, String> values = new HashMap<>();
    private int revision = -1;
    private Map<String, String> pending;
    private int pendingRevision = -1;

    public void accept(LangPayload p) {
        if (p.chunk() == 0 || p.revision() != pendingRevision) {
            pending = new HashMap<>();
            pendingRevision = p.revision();
        }
        pending.putAll(p.entries());
        if (p.chunk() == p.chunks() - 1) {
            table = Map.copyOf(pending);
            revision = pendingRevision;
            pending = null;
        }
    }

    /** Words from the editor that are not saved yet; an empty map ends it. */
    public void draft(Map<String, String> words) {
        draft = words;
    }

    /** Ends these words, unless others have come since. */
    public void drop(Map<String, String> words) {
        if (draft == words) draft = Map.of();
    }

    /** Names and numbers that stand in the texts, see {@link Slots}. */
    public void values(Map<String, String> fresh) {
        values.putAll(fresh);
    }

    public String text(String key) {
        String v = draft.getOrDefault(key, table.get(key));
        if (v != null) return Slots.fill(key, v, this::value);
        if (key.indexOf('|') > 0) { // other texts inside this one
            String[] all = key.split("\\|");
            return I18n.get(all[0], Arrays.stream(all).skip(1).map(this::text).toArray());
        }
        return I18n.exists(key) ? I18n.get(key) : key;
    }

    /** A word of the story may be a text of its own. */
    private String value(String name) {
        String v = values.get(name);
        return v != null && v.startsWith("mce.story.") ? table.getOrDefault(v, v) : v;
    }

    public int revision() {
        return revision;
    }

    public void clear() {
        table = Map.of();
        draft = Map.of();
        values.clear();
        revision = -1;
        pending = null;
        pendingRevision = -1;
    }
}
