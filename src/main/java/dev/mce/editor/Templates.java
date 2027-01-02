package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Set;
import net.minecraft.client.resources.language.I18n;

/** Starting documents for "New" and pieces for "Add" in the editor (D16). */
final class Templates {
    /** Field names whose value is player-facing text (stored as a lang key). */
    static final Set<String> TEXT_FIELDS = Set.of(
            "text",
            "prompt",
            "sub",
            "from",
            "name",
            "unknownName",
            "title",
            "description",
            "disabledReason",
            "subtitle",
            "message");

    private Templates() {}

    /**
     * A new document of {@code kind}. {@code key} makes a fresh text key for a field name and
     * stores its first text.
     */
    static JsonObject document(String kind, String ns, String id, BiKey key) {
        String json = switch (kind) {
            case "dialogue" -> """
                    { "entry": "hello", "settings": { "presentation": "hud", "autoAdvance": true }, "nodes": [
                      { "id": "hello", "type": "line", "text": "%s", "next": "end" },
                      { "id": "end", "type": "end" } ] }
                    """.formatted(key.make("text", first("hello", "Hello!")));
            case "play" -> """
                    { "entry": "step", "settings": { "presentation": "hud", "autoAdvance": true }, "nodes": [
                      { "id": "step", "type": "do", "wait": true, "next": "end", "do": [
                        { "type": "move", "pos": [0, 0, 12], "text": "%s" } ] },
                      { "id": "end", "type": "end" } ] }
                    """.formatted(key.make("text", first("way", "Go to the mark")));
            case "npc" -> """
                    { "name": "%s", "model": { "kind": "player" }, "nameplate": "always", "lookAt": { "range": 8.0 } }
                    """.formatted(key.make("name", first("character", "New character")));
            case "quest" ->
                """
                    { "title": "%s", "description": "%s", "objectives": [
                      { "id": "goal", "kind": "collect", "text": "%s", "item": "#minecraft:logs", "count": 4 } ] }
                    """.formatted(
                                key.make("title", first("quest", "New quest")),
                                key.make("description", first("errand", "What has to be done")),
                                key.make("text", first("goal", "Gather some wood")));
            case "scene" -> """
                    { "duration": 100, "letterbox": 0.1, "tracks": [
                      { "type": "camera", "keys": [ { "t": 0, "pos": [3.5, 1.8, -2], "target": "player" } ] } ] }
                    """;
            case "animation" -> """
                    {"length":40,"keys":[
                      {"t":0,"rot":{"right_arm":[0,0,0]}},
                      {"t":20,"rot":{"right_arm":[-120,0,10]}},
                      {"t":40,"rot":{"right_arm":[0,0,0]}}]}""";
            case "effect" -> """
                    {"ticks":60,"layers":[{"shape":"star","color":"#ffe9a8","colorEnd":"#8fd0ff","size":0.25,"sizeEnd":0.05,
                      "glow":true,"count":24,"life":30,"area":[1,0.4,1],"way":[0,1,0]}]}""";
            case "realm" -> """
                    { "name": "%s", "color": "#6fb4ff" }
                    """.formatted(key.make("name", first("realm", "New world")));
            case "role" -> """
                    { "hero": "me" }
                    """;
            case "folk" -> """
                    { "name": "%s", "members": [], "news": "by_word", "deeds": [
                      { "to": "hit", "much": -15, "says": "%s" } ] }
                    """.formatted(key.make("name", first("folk", "New group")), key.make("says", first("told", "I saw it: he hit one of us.")));
            case "panel" -> """
                    { "window": false, "always": true, "hides": [], "parts": [] }
                    """;
            case "note" -> """
                    { "title": "%s", "pages": [ "%s" ] }
                    """.formatted(key.make("title", first("letter", "A letter")), key.make("text", "..."));
            case "trigger" ->
                """
                    { "shape": { "sphere": { "center": [0, 0, 0], "radius": 3 } }, "anchor": "%s",
                      "repeat": "once_per_player", "actions": [ { "type": "message", "text": "%s" } ] }
                    """.formatted(id.replace('/', '_'), key.make("text", first("place", "You found a place.")));
            case "project" -> """
                    { "id": "%s:main", "title": "%s", "version": "1.0.0" }
                    """.formatted(ns, key.make("title", first("story", "My story")));
            case "variables" -> """
                    { "variables": [
                      { "id": "%s:my_flag", "type": "bool", "scope": "player", "default": false, "flag": true } ] }
                    """.formatted(ns);
            default -> "{}";
        };
        return JsonParser.parseString(json).getAsJsonObject();
    }

    /** Dialogue node types the "Add" menu offers as buttons; the rest is under [+] of "nodes". */

    /** A new unsaved document with its tree. */
    /** A scene as it was made: one shot that nobody has moved, and nothing else. */
    static boolean untouched(JsonObject scene) {
        return SceneKeys.tracks(scene).equals(document("scene", "a", "b", (f, t) -> f).get("tracks"));
    }

    static DocTree fresh(String kind, String id) {
        DocTree tree = new DocTree(kind.equals("play") ? "dialogue" : kind, id, new JsonObject());
        document(kind, tree.ns, id.substring(id.indexOf(':') + 1), tree::newKey)
                .entrySet()
                .forEach(e -> tree.doc.add(e.getKey(), e.getValue()));
        if (kind.equals("trigger")) tree.begins("actions");
        if (kind.equals("quest")) tree.begins("objectives");
        tree.dirty = true;
        return tree;
    }

    /** The words a new document starts with, in the language of the author. */
    static String first(String key, String english) {
        String k = "mce.editor.first." + key;
        return I18n.exists(k) ? I18n.get(k) : english;
    }

    /** Makes a new text key for a field and records its first text. */
    interface BiKey {
        String make(String field, String text);
    }
}
