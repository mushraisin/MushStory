package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.function.Predicate;
import net.minecraft.client.resources.language.I18n;

/** What the fields and parts of documents are called (D53). A field may be called otherwise in one place. */
final class FormWords {
    private FormWords() {}

    /** The key of the words for a field, or null when nobody has named it. */
    static String key(String context, String field, Predicate<String> exists) {
        String kind = context.substring(context.indexOf(':') + 1);
        for (String k : new String[] {"key." + kind + "." + field, "key." + field, "piece." + field, "bone." + field})
            if (exists.test("mce.editor." + k)) return "mce.editor." + k;
        return null;
    }

    static String field(String context, String field) {
        String key = key(context, field, I18n::exists);
        return key == null ? field : brief(I18n.get(key));
    }

    /** Beside a place of its own the named place is only what that one is counted from. */
    static String field(String context, String field, JsonElement of) {
        boolean from = field.equals("anchor")
                && of instanceof JsonObject o
                && (o.has("pos") || o.has("shape"))
                && !I18n.exists("mce.editor.key." + context.substring(context.indexOf(':') + 1) + ".anchor");
        return from ? I18n.get("mce.editor.key.anchor.from") : field(context, field);
    }

    /** All the words for a field, with what explains it; null when nobody has named it. */
    static String whole(DocTree tree, DocTree.Row r) {
        if (r.key() == null || !(r.parent() instanceof JsonObject o)) return null;
        String path = r.path().equals(r.key())
                ? ""
                : r.path().substring(0, r.path().length() - r.key().length() - 1);
        String key = key(Pieces.context(tree, path, o), r.key(), I18n::exists);
        return key == null ? null : I18n.get(key);
    }

    /** What follows a comma explains it to those who choose, not to those who read. */
    static String brief(String s) {
        int comma = s.indexOf(',');
        return comma < 0 ? s : s.substring(0, comma);
    }

    /** What one of a list is: its kind, or its number. */
    static String piece(String context, int i) {
        String what = context.substring(context.indexOf(':') + 1);
        for (String k : new String[] {"mce.editor.node." + what, "mce.editor.piece." + what})
            if (!what.isEmpty() && I18n.exists(k)) return brief(I18n.get(k));
        return String.valueOf(i + 1);
    }

    /** The same for one that is a radio, a phone or a mirror, as it says itself (D105). */
    static String piece(String context, JsonObject o, int i) {
        if (context.equals("action:unseen") && o.has("does"))
            return EditorText.value("does", o.get("does").getAsString());
        if (context.equals("action:skip") && !o.has("text") && !o.has("with")) return piece("action:travel", i);
        if (context.equals("action:move") && o.has("pos")) return piece("action:go_to", i);
        if (context.equals("action:dress"))
            return piece("action:dress" + (o.has("npc") ? "" : "_player") + (o.has("model") ? "" : "_off"), i);
        if (context.equals("cue")) return piece("cue_" + (CuePieces.until(o) ? "until" : CuePieces.act(o)), i);
        if (context.equals("react") && o.has("to"))
            return EditorText.value("to", o.get("to").getAsString());
        if (context.equals("step") && o.has("how"))
            return (i + 1) + ". " + EditorText.value("how", o.get("how").getAsString());
        if (context.equals("option") && o.has("by"))
            return piece("option_" + o.get("by").getAsString(), i);
        if (context.equals("hidden")) return piece(o.has("npc") ? "hidden_npc" : "hidden_words", i);
        if (context.equals("round"))
            for (String k : new String[] {"build", "unlit", "from", "do"})
                if (o.has(k)) return piece("round_" + (k.equals("from") ? "swap" : k), i);
        String by = o.has("by") ? o.get("by").getAsString() : "";
        String own = context + "_" + by;
        boolean known = context.matches("action:(device|call)")
                && I18n.exists("mce.editor.piece." + own.substring(own.indexOf(':') + 1));
        return piece(known ? own : context, i);
    }

    /** "One more ..." for a list. */
    static String add(String list) {
        String key = "mce.editor.more." + list;
        return I18n.get(I18n.exists(key) ? key : "mce.editor.more");
    }
}
