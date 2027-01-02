package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.language.I18n;

/**
 * The main things of a document are shown also while they are not set, so that nobody has to know that they are to be
 * looked for under "More settings" (D146).
 */
final class Offers {
    /** No field: where the character stands in this world. */
    static final String STANDS = "@stands";

    private static final Map<String, List<String>> MAIN = Map.of(
            "doc:folk", List.of("about", "item", "color", "start", "news", "late", "shown", "common"),
            "doc:role", List.of("hero", "name", "about", "room", "state", "require", "shut", "price", "anchor", "health", "speed", "power", "doing"),
            "doc:npc", List.of(STANDS, "dialogue", "talks", "day", "routine", "mainhand", "wears", "looks", "idle", "speed"),
            "model", List.of("skin"),
            "doc:quest", List.of("giver", "rewards", "next"),
            "doc:trigger", List.of("require"),
            "doc:realm", List.of("about", "anchor", "state", "require", "shut", "comes", "death", "spawn", "keeps", "abyss", "hurt", "builds", "monsters", "pvp", "fall", "starve", "mode"),
            "doc:panel", List.of("key", "require"),
            "doc:project",
                    List.of(
                            "start",
                            "autoStart",
                            "style",
                            "wounds",
                            "hunger",
                            "bag",
                            "focus",
                            "map",
                            "growth",
                            "fragments",
                            "trade",
                            "sky",
                            "belt",
                            "fine",
                            "moves",
                            "face",
                            "pause",
                            "tasks",
                            "death",
                            "keeps",
                            "abyss"));

    private Offers() {}

    static List<String> of(DocTree tree, DocTree.Row r, String context) {
        List<String> main = MAIN.getOrDefault(context, List.of());
        if (main.isEmpty()) return main;
        List<String> may = Pieces.fields(tree, r).stream().map(Piece::name).toList();
        return main.stream().filter(k -> k.equals(STANDS) || may.contains(k)).toList();
    }

    /** What stands in the line: how it is now. */
    static String words(DocTree tree, DocTree.Row r) {
        String key = "mce.editor.offer." + tree.kind + "." + r.key();
        if (r.parent() instanceof JsonObject o && o.has("type")) { // one of an action
            String own = "mce.editor.offer.action." + o.get("type").getAsString() + "." + r.key();
            if (I18n.exists(own)) return I18n.get(own);
        }
        if (tree.kind.equals("project") && !dev.mce.core.Ready.here() && r.key().matches("sky|moves|face")) return I18n.get("mce.editor.offer.as_game");
        return I18n.get(I18n.exists(key) ? key : "mce.editor.offer");
    }

    /**
     * Whether the author chooses the value itself, so nothing is written until then; else a part is put in that is
     * filled in after.
     */
    static boolean chosen(Piece p) {
        JsonElement v = com.google.gson.JsonParser.parseString(p.json());
        return v.isJsonPrimitive()
                && v.getAsJsonPrimitive().isString()
                && !v.getAsString().startsWith("@text");
    }

    /** What is made out of another document knows where it comes from: who speaks, and a name to find it by. */
    static DocTree begun(DocTree from, Suggest.Link to) {
        DocTree fresh = Templates.fresh(to.kind(), to.id());
        if (!fresh.doc.has("title") && !fresh.doc.has("name")) {
            String more = to.id().replaceAll(".*_(\\d+)$", " $1");
            fresh.call(from.name() + (more.equals(to.id()) ? "" : more));
        }
        if (to.kind().equals("scene"))
            SceneStart.among(fresh, from.kind.equals("npc") ? List.of(from.id) : Cast.of(from.doc));
        if (from.kind.equals("npc") && fresh.doc.get("nodes") instanceof JsonArray all)
            for (JsonElement e : all)
                if (e instanceof JsonObject n && n.get("type").getAsString().equals("line"))
                    n.addProperty("speaker", from.id);
        String giver = switch (from.kind) {
            case "npc" -> from.id;
            case "dialogue" -> new DialogueGraph(from).speaker();
            default -> "";
        };
        if (to.kind().equals("quest") && !giver.isEmpty()) fresh.doc.addProperty("giver", giver);
        fresh.begun = fresh.doc.has("title") ? "title" : fresh.doc.has("name") ? "name" : null;
        return fresh;
    }
}
