package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** The kinds of documents, in the order of the tabs. */
final class Kinds {
    static final String[] ALL = {
        "project", "dialogue", "npc", "quest", "realm", "role", "folk", "panel", "note", "scene", "animation", "effect", "trigger", "variables"
    };

    private Kinds() {}

    /** Whether a ready one can be taken to change it. */
    static boolean copied(String kind) {
        return !kind.equals("variables") && !kind.equals("project");
    }

    /** The picture of a kind of documents. */
    static Icon icon(String kind) {
        if (kind.equals("project")) return Icon.START;
        if (kind.equals("realm")) return Icon.WORLD;
        if (kind.equals("role")) return Icon.STAR;
        if (kind.equals("folk")) return Icon.NPC;
        if (kind.equals("panel")) return Icon.FIELD;
        return kind.equals("dialogue") ? Icon.TALK : Icon.of(kind, Icon.GOAL);
    }

    /** What an open document is called: its kind and its name. */
    static Component title(DocTree tree, EditorKnown known) {
        String own = tree.text.getOrDefault(tree.called(), "");
        if (tree.kind.equals("role") && own.isBlank()) return Component.translatable("mce.editor.one.role"); // whoever plays gives the name
        return Component.translatable("mce.editor.one." + (plays(tree) ? "play" : tree.kind))
                .append(": " + (own.isBlank() ? known.called(tree.kind, tree.id) : own));
    }

    /** A dialogue that begins with what the player does is a piece of the game. */
    private static boolean plays(DocTree tree) {
        if (!tree.kind.equals("dialogue") || !tree.doc.has("nodes")) return false;
        String entry = DialogueGraph.text(tree.doc, "entry");
        for (var n : DialogueGraph.list(tree.doc, "nodes"))
            if (DialogueGraph.text(n.getAsJsonObject(), "id").equals(entry)) return DialogueGraph.text(n.getAsJsonObject(), "type").equals("do");
        return false;
    }

    /** What a document is called in plain words, or nothing. */
    static String label(JsonObject d) {
        if (d.has("label")) return d.get("label").getAsString();
        String id = d.get("id").getAsString(); // what the mod brings has its name in the files of the mod
        if (!id.startsWith("mce:")) return "";
        for (String kind : new String[] {"effect", "npc", "anim"}) {
            String ready = "mce." + kind + "." + id.substring(4);
            if (I18n.exists(ready)) return I18n.get(ready);
        }
        return "";
    }

    static Component name(String kind) {
        return Component.translatable("mce.editor.kind." + kind);
    }

    /** Where each tab begins and the last one ends, as wide as its words; the last number is 1 if pictures are needed. */
    static int[] tabs(Font font, int room) {
        int n = ALL.length, words = 0;
        int[] wide = new int[n];
        for (int i = 0; i < n; i++) words += wide[i] = font.width(name(ALL[i])) + 10;
        int spare = Math.max(0, room - words) / n;
        boolean pictures = spare >= Icon.SIZE + 5;
        for (int over = words - room; over > 0; pictures = true) { // the longest are shown by their pictures alone
            int most = 0;
            for (int i = 1; i < n; i++) if (wide[i] > wide[most]) most = i;
            if (wide[most] <= ALONE) break;
            over -= wide[most] - ALONE;
            wide[most] = ALONE;
        }
        int[] out = new int[n + 2];
        for (int i = 0; i < n; i++) out[i + 1] = out[i] + wide[i] + Math.min(spare, 28);
        out[n + 1] = pictures ? 1 : 0;
        return out;
    }

    private static final int ALONE = 22;
}
