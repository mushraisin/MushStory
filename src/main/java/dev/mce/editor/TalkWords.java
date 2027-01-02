package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.Cue;
import net.minecraft.client.resources.language.I18n;

/** What people do in a talk, said in a few words: "goes - Noor", "takes a pose: crossed arms" (D150). */
final class TalkWords {
    final NodeWords nodes;
    private final FormValues values;
    private final Spots spots;

    TalkWords(EditorSession session, DocTree tree, FormValues values) {
        this.values = values;
        nodes = new NodeWords(tree, values::name);
        spots = new Spots(session, tree);
    }

    static String them() {
        return I18n.get("mce.editor.value.them");
    }

    String person(String id) {
        if (id.isEmpty()) return I18n.get("mce.editor.talk.nobody");
        if (id.equals(Cast.THEM)) return them();
        return id.equals(Cue.PLAYER)
                ? I18n.get("mce.editor.value.player")
                : id.contains(":") ? values.name("npc", id) : EditorText.value("to", id);
    }

    static Icon icon(JsonObject cue) {
        return switch (CuePieces.act(cue)) {
            case "wait" -> CuePieces.until(cue) ? Icon.WAIT : Icon.PAUSE;
            case "until" -> Icon.WAIT;
            case "wear" -> Icon.NPC;
            case "look" -> Icon.EYE;
            case "pose" -> Icon.NPC;
            case "move" -> Icon.WAVE;
            case "face" -> Icon.FACE;
            case "go" -> Icon.WALK;
            case "use" -> Icon.THING;
            case "follow" -> Icon.LEAD;
            case "give" -> Icon.GIVE;
            case "hold", "take" -> Icon.COLLECT;
            case "come" -> Icon.SPAWN;
            case "leave" -> Icon.LEAVE;
            case "free" -> Icon.LOOP;
            case "view" -> Icon.CAMERA;
            default -> Icon.SPARK;
        };
    }

    /** Whether somebody does it, not the camera or the story. */
    static boolean body(JsonObject cue) {
        return CuePieces.fits(cue, "who") && !CuePieces.pause(cue);
    }

    static String seconds(JsonObject cue) {
        return FormValues.number(cue.has("seconds") ? cue.get("seconds").getAsDouble() : 0.7);
    }

    /** Without who does it. */
    String cue(JsonObject c, String path) {
        String act = CuePieces.act(c), key = "mce.editor.cue." + act, whom = whom(c, path);
        return switch (act) {
            case "wait" -> CuePieces.until(c) ? I18n.get("mce.editor.cue.until", person(DialogueGraph.text(c, "who"))) : I18n.get(key, seconds(c));
            case "look" ->
                switch (DialogueGraph.text(c, "to")) {
                    case Cue.AWAY -> I18n.get(key + ".away");
                    case Cue.DOWN -> I18n.get(key + ".down");
                    default -> whom.isEmpty() ? I18n.get(key + ".back") : I18n.get(key, whom);
                };
            case "pose", "move" -> c.has("anim") ? I18n.get(key, value(c, path, "anim")) : I18n.get(key + ".back");
            case "face" -> {
                String what = value(c, path, c.has("anim") ? "anim" : "mood");
                String says = what.isEmpty() ? I18n.get(key + ".back") : I18n.get(key, what);
                yield c.has("stays") ? I18n.get(key + ".stays", says) : c.has("seconds") ? I18n.get(key + ".for", says, seconds(c)) : says;
            }
            case "hold" -> c.has("item") ? I18n.get(key, value(c, path, "item")) : I18n.get(key + ".back");
            case "give", "take" -> {
                String to = whom.isEmpty() ? person(Cue.PLAYER) : whom;
                yield c.has("item") ? I18n.get(key, to, value(c, path, "item")) : I18n.get(key + ".held", to);
            }
            case "use" -> whom.isEmpty() ? value(c, path, "how") : I18n.get(key, value(c, path, "how"), whom);
            case "view" -> I18n.get(key, value(c, path, "view"));
            case "do" -> {
                String does = nodes.about(c);
                yield does.isEmpty() ? I18n.get(key) : does;
            }
            default -> whom.isEmpty() ? I18n.get(key + ".alone") : I18n.get(key, whom);
        };
    }

    private String whom(JsonObject c, String path) {
        String to = DialogueGraph.text(c, "to");
        if (!to.isEmpty()) return person(to);
        for (String k : new String[] {"pos", "anchor"}) {
            if (!c.has(k)) continue;
            return spots.of(row(c, path, k)).map(Spots.Spot::name).orElse("");
        }
        return "";
    }

    private String value(JsonObject c, String path, String key) {
        return c.has(key) ? values.text(row(c, path, key)) : key.equals("how") ? EditorText.value("how", "use") : "";
    }

    private static DocTree.Row row(JsonObject c, String path, String key) {
        return new DocTree.Row(path + "." + key, 0, c.get(key), c, key, -1);
    }

    /** A part that says nothing, with what it does. */
    String part(JsonObject n) {
        String type = NodeWords.type(n), about = nodes.about(n);
        if (DialogueGraph.text(n, "type").equals("choice")) return I18n.get("mce.editor.talk.answers");
        if (DialogueGraph.text(n, "type").equals("until")) about = nodes.condition("when", n);
        if (DialogueGraph.text(n, "type").equals("do") && !about.isEmpty()) return DocWords.large(about);
        return about.isEmpty() ? type : type + ": " + about;
    }
}
