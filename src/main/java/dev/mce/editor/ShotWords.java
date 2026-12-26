package dev.mce.editor;

import com.google.gson.JsonObject;
import net.minecraft.client.resources.language.I18n;

/** What a shot is called: its own name, else what the camera does in it (D184). */
final class ShotWords {
    private ShotWords() {}

    static String of(DocTree tree, Shots.Shot s) {
        JsonObject k = s.first();
        String name = k.has("shot") ? k.get("shot").getAsString() : "";
        if (!name.isEmpty() && !name.equals(Shots.PASS)) {
            String ready = "mce.editor.shot." + name;
            return I18n.exists(ready) ? I18n.get(ready) : name;
        }
        String who = who(tree, k);
        return switch (Shots.way(s)) {
            case STILL -> I18n.get("mce.editor.cut.does.still");
            case GO -> I18n.get("mce.editor.cut.does.go");
            case AROUND -> I18n.get("mce.editor.cut.does.around", who);
            case FOLLOW -> I18n.get("mce.editor.cut.does.follow", who);
            case EYES -> I18n.get("mce.editor.cut.does.eyes", who);
        };
    }

    /** Whom a shot is about, by name; empty when it is about a place. */
    static String who(DocTree tree, JsonObject key) {
        if (!key.has("target") || !key.get("target").isJsonPrimitive()) return "";
        return Script.who(tree, key.get("target").getAsString());
    }
}
