package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** A scene told in plain sentences, in the order things happen (D77). */
final class Script {
    /** What one key does. */
    record Line(int time, int track, int key, String type, String words) {}

    private Script() {}

    static List<Line> of(DocTree tree) {
        List<Line> out = new ArrayList<>();
        for (int t = 0; t < SceneKeys.tracks(tree.doc).size(); t++) {
            JsonObject track = SceneKeys.track(tree.doc, t);
            String type = track.get("type").getAsString();
            for (int k = 0; k < SceneKeys.keys(tree.doc, t).size(); k++) {
                JsonObject key = SceneKeys.key(tree.doc, t, k);
                JsonObject before = k == 0 ? null : SceneKeys.key(tree.doc, t, k - 1);
                // turning round is not worth a line
                if (k > 0 && type.equals("actor") && still(key, before)) continue;
                String words = words(tree, type, track, key, before);
                out.add(new Line(
                        SceneKeys.number(key, "t"),
                        t,
                        k,
                        type,
                        Character.toUpperCase(words.charAt(0)) + words.substring(1)));
            }
        }
        out.sort(Comparator.comparingInt(Line::time)); // keeps the order of tracks at one moment
        return out;
    }

    private static String say(String what, Object... with) {
        return I18n.get("mce.editor.say." + what, with);
    }

    private static String text(JsonObject o, String field) {
        return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : "";
    }

    private static String told(DocTree tree, JsonObject o) {
        String key = text(o, "text");
        return key.isEmpty() ? "..." : tree.text.getOrDefault(key, "...");
    }

    /** The player, an actor or a thing by its name. */
    static String who(DocTree tree, String id) {
        String bare = id.replaceFirst("^actor:", "");
        for (String list : new String[] {"props", "actors"}) {
            if (!tree.doc.has(list)) continue;
            for (JsonElement e : tree.doc.getAsJsonArray(list)) {
                JsonObject o = e.getAsJsonObject();
                if (!text(o, "id").equals(bare)) continue;
                for (String kind : new String[] {"item", "block", "entity"})
                    if (o.has(kind)) return Called.brief(kind, text(o, kind));
                if (o.has("light")) return I18n.get("mce.editor.thing.light");
                if (o.has("npc") && tree.known != null)
                    for (Suggest.Option npc : tree.known.of("npc"))
                        if (npc.value().equals(text(o, "npc")) && !npc.label().isBlank()) return npc.label();
            }
        }
        String name = EditorText.value(bare);
        return name.isEmpty() ? id : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + name.substring(1);
    }

    private static boolean still(JsonObject key, JsonObject before) {
        return key.has("pos") && key.get("pos").equals(before.get("pos")) && !key.has("with") && !before.has("with");
    }

    /** A shot made by a step has a name (D120), others say from where they look. */
    private static String shot(JsonObject key) {
        String name = "mce.editor.shot." + text(key, "shot");
        return I18n.exists(name) ? I18n.get(name) : CameraView.name(CameraView.of(key));
    }

    private static String words(DocTree tree, String type, JsonObject track, JsonObject key, JsonObject before) {
        String who = track.has("target") ? who(tree, text(track, "target")) : "";
        boolean moved = before != null && key.has("pos") && !key.get("pos").equals(before.get("pos"));
        return switch (type) {
            case "camera" -> say(key.has("cut") ? "camera_cut" : "camera", shot(key));
            case "subtitle" -> say("subtitle", told(tree, key));
            case "text" -> say("text", told(tree, key));
            case "audio" -> say("audio", Called.brief("sound", text(key, "sound")));
            case "sky" -> say("sky", EditorText.value("look", key.has("look") ? text(key, "look") : "usual"));
            case "planet" -> say(key.has("hidden") ? "planet_hidden" : before == null ? "planet" : "planet_goes");
            case "anim" ->
                text(key, "anim").equals("mce:none")
                        ? say("anim_none", who)
                        : say("anim", who, Called.brief("animation", text(key, "anim")));
            case "pose" -> say(key.has("free") ? "anim_none" : "pose", who);
            case "actor" -> {
                if (key.has("with")) yield say("with", who, who(tree, text(key, "with")));
                yield say(moved ? "walk" : "stand", who);
            }
            case "prop" -> {
                if (key.has("hidden")) yield say("prop_hidden", who);
                if (key.has("on")) yield say("prop_on", who, who(tree, text(key, "on")));
                yield say(moved ? "prop_move" : "prop_lie", who);
            }
            default -> event(tree, key);
        };
    }

    static String event(DocTree tree, JsonObject key) {
        String action = text(key, "action");
        return switch (action) {
            case "do" -> {
                List<String> all = new ArrayList<>();
                key.getAsJsonArray("do").forEach(a -> all.add(action(tree, a.getAsJsonObject())));
                yield String.join(", ", all);
            }
            case "control" -> say("control", told(tree, key));
            case "effect" -> say("effect", Called.brief("effect", text(key, "effect")));
            case "hold" ->
                text(key, "item").equals("minecraft:air")
                        ? say("hold_none", who(tree, text(key, "actor")))
                        : say("hold", who(tree, text(key, "actor")), Called.brief("item", text(key, "item")));
            case "touch" ->
                key.has("to")
                        ? say("touch", who(tree, text(key, "actor")), who(tree, text(key, "to")))
                        : say("reach", who(tree, text(key, "actor")));
            case "block" -> say("block", Called.brief("block", text(key, "block")));
            case "weather" -> say("weather", EditorText.value(text(key, "weather")));
            case "checkpoint" -> say("checkpoint", text(key, "name"));
            case "jump" -> say("jump", text(key, "to"));
            default -> FormWords.piece("key:" + action, 0);
        };
    }

    private static String action(DocTree tree, JsonObject a) {
        String words = FormWords.piece("action:" + text(a, "type"), 0);
        return a.has("text") ? words + " \"" + told(tree, a) + "\"" : words;
    }
}
