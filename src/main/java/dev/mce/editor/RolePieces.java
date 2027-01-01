package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.RoleDef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Characters of the player (D257); same notation as {@link Pieces}. */
final class RolePieces {
    private RolePieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("role_open", "{'type':'role','role':'@role','be':'open'}"),
            p("role_lock", "{'type':'role','role':'@role','be':'lock'}"),
            p("role_hide", "{'type':'role','role':'@role','be':'hide'}"),
            p("role_play", "{'type':'role','role':'@role','be':'play'}"),
            p("role_points", "{'type':'role','role':'@role','be':'points','much':1}"),
            p("role_learn", "{'type':'role','role':'@role','be':'learn','step':'strong'}"),
            p("role_forget", "{'type':'role','role':'@role','be':'forget'}"),
            p("roles", "{'type':'roles'}"));

    /** Elements of the lists in the document itself. */
    private static final Map<String, List<Piece>> LISTS = Map.of(
            "steps",
            List.of(
                    p("step_health", "{'id':'@id','name':'@text','item':'minecraft:golden_apple','gives':[{'what':'health','much':2}]}"),
                    p("step_power", "{'id':'@id','name':'@text','item':'minecraft:iron_sword','gives':[{'what':'power','much':10}]}"),
                    p("step_speed", "{'id':'@id','name':'@text','item':'minecraft:feather','gives':[{'what':'speed','much':5}]}"),
                    p("step_own", "{'id':'@id','name':'@text','item':'minecraft:book','then':[{'type':'message','text':'@text'}]}")),
            "gives", List.of(p("gift", "{'what':'speed','much':5}")),
            "needs", List.of(p("step_id", "'strong'")),
            "tasks", List.of(p("role_task", "{'quest':'@quest'}")),
            "talks", List.of(p("role_talk", "{'dialogue':'@dialogue','name':'@text','with':'@npc'}")),
            "changes", List.of(p("change", "{'require':{'fn':'flag','id':'@variable'},'state':'open'}")),
            "items", List.of(p("thing", "{'item':'minecraft:bread','count':1}")));

    /** Null where the list is none of these. */
    static List<Piece> elements(DocTree tree, String path) {
        if (path.endsWith("only") && Suggest.roles(tree, path)) return List.of(p("role_one", "'@role'"));
        if (!tree.kind.equals("role")) return null;
        if (!path.matches("steps|tasks|talks|changes|items|steps\\[\\d+]\\.(gives|needs)")) return null;
        return LISTS.get(path.substring(path.lastIndexOf('.') + 1));
    }

    /** What an object of the document is, or null. */
    static String context(String path) {
        if (path.matches("steps\\[\\d+]")) return "role_step";
        if (path.matches("steps\\[\\d+]\\.gives\\[\\d+]")) return "role_gift";
        if (path.matches("tasks\\[\\d+]")) return "role_task";
        if (path.matches("talks\\[\\d+]")) return "role_talk";
        if (path.matches("changes\\[\\d+]")) return "role_change";
        return null;
    }

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "doc:role",
            Piece.join(
                    List.of(
                            p("hero", "role_hero", "'@npc'"),
                            p("name", "role_name", "'@text'"),
                            p("about", "role_about", "'@text'"),
                            p("color", "'#ffcf8f'"),
                            p("room", "role_room", "'study'"),
                            p("state", "role_state", "'locked'"),
                            p("shut", "'@text'"),
                            p("changes", "[{'require':{'fn':'flag','id':'@variable'},'state':'open'}]"),
                            p("plays", "false"),
                            p("price", "'fragments'"),
                            p("steps", "[{'id':'strong','name':'@text','item':'minecraft:iron_sword','gives':[{'what':'power','much':10}]}]"),
                            p("tasks", "[{'quest':'@quest'}]"),
                            p("talks", "[{'dialogue':'@dialogue','name':'@text','with':'@npc'}]"),
                            p("anchor", "role_anchor", "'@anchor'"),
                            p("items", "role_items", "[{'item':'minecraft:bread','count':3}]"),
                            p("health", "role_health", "30"),
                            p("speed", "role_speed", "1.1"),
                            p("power", "role_power", "1.2"),
                            p("doing", "role_doing", "'mce:sit'"),
                            p("can", "role_can", "[{'type':'message','text':'@text'}]")),
                    Pieces.condition("require")),
            "role_change",
            List.of(
                    p("name", "role_name", "'@text'"),
                    p("about", "role_about", "'@text'"),
                    p("state", "role_state", "'open'"),
                    p("room", "role_room", "'camp'"),
                    p("shut", "'@text'")),
            "role_step",
            Piece.join(
                    List.of(
                            p("about", "'@text'"),
                            p("item", "'minecraft:book'"),
                            p("cost", "2"),
                            p("more", "1"),
                            p("times", "3"),
                            p("needs", "['strong']"),
                            p("gives", "[{'what':'speed','much':5}]"),
                            p("then", "[{'type':'message','text':'@text'}]")),
                    Pieces.condition("require")),
            "role_gift", List.of(p("much", "5")),
            "role_task", Piece.join(List.of(p("points", "2")), Pieces.condition("require")),
            "role_talk",
            Piece.join(List.of(p("with", "'@npc'"), p("points", "1"), p("again", "false")), Pieces.condition("require")),
            "action:role", List.of(p("much", "1"), p("step", "'strong'"), p("all", "true")),
            "action:roles", List.of(p("only", "roles_only", "['@role']"), p("at", "roles_at", "'@role'")));

    /** The words a line may have, or "". */
    static String closed(DocTree tree, String key) {
        if (!tree.kind.equals("role")) return "";
        return switch (key) {
            case "room" -> Arrays.stream(RoleDef.Room.values()).map(r -> r.id).collect(Collectors.joining(" "));
            case "price" -> "points fragments levels";
            case "state" -> "open locked hidden";
            default -> "";
        };
    }

    /** Steps of this document, for what comes before one of them. */
    static List<Suggest.Option> steps(DocTree tree) {
        List<Suggest.Option> out = new ArrayList<>();
        if (!(tree.doc.get("steps") instanceof JsonArray all)) return out;
        for (JsonElement e : all)
            if (e instanceof JsonObject o)
                out.add(new Suggest.Option(Suggest.text(o, "id"), tree.text.getOrDefault(Suggest.text(o, "name"), "")));
        return out;
    }
}
