package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** The parts of a talk in words: what they are, what they say or do, and which trouble they have. */
final class NodeWords {
    private static final List<String> NAMED = List.of("npc", "quest", "scene", "note", "realm", "role", "folk", "panel", "dialogue");

    private final DocTree tree;
    private final Known names;

    /** Shows a story id the way people read it. */
    interface Known {
        String name(String source, String id);
    }

    NodeWords(DocTree tree, Known names) {
        this.tree = tree;
        this.names = names;
    }

    String name(String source, String id) {
        return names.name(source, id);
    }

    String about(JsonObject n) {
        if (n.has("view") && n.has("npc"))
            return EditorText.value("view", DialogueGraph.text(n, "view")) + ": "
                    + names.name("npc", DialogueGraph.text(n, "npc"));
        if (n.get("do") instanceof JsonArray all) { // what it does, each in a few words
            List<String> out = new ArrayList<>();
            for (var a : all) {
                JsonObject o = a.getAsJsonObject();
                if (DialogueGraph.text(o, "type").equals("wear")) out.add(clothes(o));
                else if (DialogueGraph.text(o, "type").equals("dress")) out.add(looks(o));
                else out.add(FormWords.piece("action:" + DialogueGraph.text(o, "type"), o, 0));
            }
            return String.join(", ", out);
        }
        for (String k : new String[] {"text", "prompt"}) {
            if (n.has(k)) return tree.text.getOrDefault(DialogueGraph.text(n, k), "");
        }
        for (String k :
                new String[] {"var", "item", "quest", "scene", "npc", "sound", "anim", "actor", "name", "ending"}) {
            if (!n.has(k)) continue;
            String extra = n.has("value")
                    ? " " + (n.has("op") ? DialogueGraph.text(n, "op") : "=") + " " + n.get("value")
                    : n.has("count")
                            ? " x" + n.get("count")
                            : n.has("action") ? ": " + EditorText.value("action", DialogueGraph.text(n, "action")) : "";
            String what = DialogueGraph.text(n, k);
            return (NAMED.contains(k) ? names.name(k, what) : EditorText.value(k, what)) + extra;
        }
        if (n.has("view")) return EditorText.value("view", DialogueGraph.text(n, "view"));
        return n.has("ticks") ? n.get("ticks").getAsInt() / 20f + " " + I18n.get("mce.editor.key.seconds") : "";
    }

    private String clothes(JsonObject o) {
        String who = names.name("npc", DialogueGraph.text(o, "npc"));
        if (!(o.get("wears") instanceof JsonArray all) || all.isEmpty()) return I18n.get("mce.editor.cue.bare", who);
        List<String> on = new ArrayList<>();
        all.forEach(x -> on.add(Called.brief("item", x.getAsString())));
        return I18n.get("mce.editor.cue.wear", who, String.join(", ", on));
    }

    private String looks(JsonObject o) {
        String who = o.has("npc") ? names.name("npc", DialogueGraph.text(o, "npc")) : I18n.get("mce.editor.value.player");
        String skin = o.get("model") instanceof JsonObject m ? DialogueGraph.text(m, "skin") : "";
        if (!o.has("model")) return I18n.get("mce.editor.cue.dress_off", who);
        return skin.isEmpty() ? I18n.get("mce.editor.cue.dress.any", who) : I18n.get("mce.editor.cue.dress", who, SkinsScreen.name(skin));
    }

    /** The problem the server found in a node, or null. */
    String error(int index) {
        String path = "nodes[" + index + "]";
        for (Map.Entry<String, String> e : tree.errors.entrySet())
            if (e.getKey().startsWith(path)) return e.getValue();
        return null;
    }

    static String type(JsonObject n) {
        String key = "mce.editor.node." + DialogueGraph.text(n, "type");
        return net.minecraft.client.resources.language.I18n.exists(key)
                ? Component.translatable(key).getString()
                : DialogueGraph.text(n, "type");
    }

    String way(DialogueGraph.Port p) {
        return switch (p.kind()) {
            case NEXT -> "";
            case OPTION ->
                tree.text.getOrDefault(
                        DialogueGraph.text(p.holder(), "text"),
                        p.holder().has("by")
                                ? I18n.get("mce.gesture." + p.holder().get("by").getAsString())
                                : "");
            case CASE -> Component.translatable("mce.editor.graph.if").getString() + " " + condition(p.holder());
            case ELSE -> Component.translatable("mce.editor.graph.else").getString();
            case TIMEOUT -> Component.translatable("mce.editor.graph.timeout").getString();
        };
    }

    /** A condition in words; characters by their names, the rest by their short ids. */
    String condition(JsonObject c) {
        return condition("if", c);
    }

    String condition(String key, JsonObject c) {
        if (!c.has(key)) return "?";
        return Conditions.say(
                c.get(key),
                (source, id) -> NAMED.contains(source) || source.equals("item") ? names.name(source, id) : id.substring(id.indexOf(':') + 1));
    }

    static Icon icon(JsonObject n) {
        String type = DialogueGraph.text(n, "type");
        return switch (type) {
            case "line" -> Icon.TALK;
            case "act" -> Icon.ANIMATION;
            case "wait" -> Icon.PAUSE;
            case "until" -> Icon.WAIT;
            case "do" -> n.get("do") instanceof JsonArray all && !all.isEmpty() ? icon(all.get(0).getAsJsonObject()) : Icon.GOAL;
            case "boss", "duel", "summon", "kill" -> Icon.KILL;
            case "chase", "move_player", "move", "journey", "climb" -> Icon.WALK;
            case "hunt", "unseen", "eyes", "fear", "scare", "vision", "look", "focus", "lens" -> Icon.EYE;
            case "beams", "code", "rune", "shadow", "board", "heart" -> Icon.RIDDLE;
            case "unearth", "examine", "clue", "scatter", "inquiry" -> Icon.SEARCH;
            case "defend" -> Icon.HOLD;
            case "happening" -> Icon.STAR;
            case "mover" -> Icon.UP;
            case "land_wave" -> Icon.WAVE;
            case "rift" -> Icon.BREAK;
            case "build" -> Icon.FIELD;
            case "weightless" -> Icon.UP;
            case "ray" -> Icon.SPARK;
            case "dome" -> Icon.HOLD;
            case "gun" -> Icon.ARROW;
            case "effort" -> Icon.PUSH;
            case "haunt" -> Icon.ALERT;
            case "loose" -> Icon.LINK;
            case "shove" -> Icon.PUSH;
            case "tape" -> Icon.CAMERA;
            case "dolls" -> Icon.NPC;
            case "melody", "music", "noise" -> Icon.SOUND;
            case "screen_text", "message", "title", "chapter", "credits", "comic" -> Icon.TEXT;
            case "chat", "dialogue", "call", "talk" -> Icon.TALK;
            case "errand", "companion", "role", "roles", "twin", "standing" -> Icon.NPC;
            case "offer", "ask", "item", "xp", "purse" -> Icon.GIVE;
            case "stand" -> Icon.PUT;
            case "door", "device" -> Icon.LOCK;
            case "map", "map_place", "realm", "realms", "zone", "corridor" -> Icon.WORLD;
            case "weather", "time", "disaster", "outdoors" -> Icon.SKY;
            case "timer", "timer_stop", "later" -> Icon.WAIT;
            case "lights", "handlight", "memory_moth" -> Icon.SPARK;
            case "dress", "wear", "face" -> Icon.FACE;
            case "together", "bond" -> Icon.HUG;
            case "glass" -> Icon.MIRROR;
            case "shop" -> Icon.COLLECT;
            case "particle", "potion" -> Icon.EFFECT;
            default -> Icon.of(type, Icon.GOAL);
        };
    }

    static int color(JsonObject n) {
        return switch (DialogueGraph.text(n, "type")) {
            case "line" -> Ui.blue();
            case "choice" -> Ui.gold();
            case "branch" -> 0xFFC9A3F0;
            case "end" -> Ui.red();
            case "start" -> Ui.green();
            case "scene", "camera", "animation", "sound", "spawn", "despawn", "lead", "teleport" -> 0xFF7FD3D0;
            default -> Ui.muted();
        };
    }
}
