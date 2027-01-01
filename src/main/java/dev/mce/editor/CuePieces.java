package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What people do at a word of a line or between lines (D147); same notation as {@link Pieces}. */
final class CuePieces {
    private CuePieces() {}

    /** In the order they are offered: what is needed most comes first. */
    static final List<Piece> ALL = List.of(
            p("wait", "cue_wait", "{'act':'wait','seconds':0.8}"),
            p("until", "cue_until", "{'act':'wait','who':'@npc'}"),
            p("look", "cue_look", "{'act':'look','to':'player'}"),
            p("pose", "cue_pose", "{'act':'pose','anim':'mce:cross_arms'}"),
            p("move", "cue_move", "{'act':'move','anim':'mce:talk_nod'}"),
            p("face", "cue_face", "{'act':'face','mood':'happy'}"),
            p("go", "cue_go", "{'act':'go','to':'player'}"),
            p("use", "cue_use", "{'act':'use','pos':[2,0,0]}"),
            p("follow", "cue_follow", "{'act':'follow','to':'player'}"),
            p("give", "cue_give", "{'act':'give','to':'player','item':'minecraft:bread'}"),
            p("take", "cue_take", "{'act':'take','to':'player','item':'minecraft:bread'}"),
            p("hold", "cue_hold", "{'act':'hold','item':'minecraft:lantern'}"),
            p("wear", "cue_wear", "{'act':'do','do':[{'type':'wear','npc':'@npc'}]}"),
            p("come", "cue_come", "{'act':'come','pos':[3,0,3]}"),
            p("leave", "cue_leave", "{'act':'leave','pos':[8,0,0]}"),
            p("free", "cue_free", "{'act':'free'}"),
            p("view", "cue_view", "{'act':'view','view':'face'}"),
            p("do", "cue_do", "{'act':'do','do':[{'type':'message','text':'@text'}]}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "cue",
            List.of(
                    p("who", "cue_who", "'@npc'"),
                    p("to", "cue_to", "'player'"),
                    p("pos", "[2,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("head", "cue_head", "true"),
                    p("anim", "'mce:cross_arms'"),
                    p("mood", "'happy'"),
                    p("item", "'minecraft:lantern'"),
                    p("seconds", "2.0"),
                    p("speed", "0.8"),
                    p("view", "'face'"),
                    p("how", "'auto'"),
                    p("stays", "cue_stays", "true"),
                    p("meanwhile", "cue_meanwhile", "true"),
                    p("at", "cue_at", "1"),
                    p("do", "[{'type':'message','text':'@text'}]")));

    private static final Map<String, Set<String>> OF = Map.ofEntries(
            Map.entry("look", Set.of("who", "to", "pos", "anchor", "head")),
            Map.entry("pose", Set.of("who", "anim")),
            Map.entry("move", Set.of("who", "anim")),
            Map.entry("face", Set.of("who", "mood", "anim", "seconds", "stays")),
            Map.entry("hold", Set.of("who", "item")),
            Map.entry("go", Set.of("who", "to", "pos", "anchor", "speed", "anim", "meanwhile")),
            Map.entry("use", Set.of("who", "pos", "anchor", "how", "anim", "item", "seconds", "speed", "meanwhile")),
            Map.entry("give", Set.of("who", "to", "item", "speed", "meanwhile")),
            Map.entry("take", Set.of("who", "to", "item", "meanwhile")),
            Map.entry("come", Set.of("who", "to", "pos", "anchor")),
            Map.entry("leave", Set.of("who", "to", "pos", "anchor", "speed", "anim", "meanwhile")),
            Map.entry("follow", Set.of("who", "to", "speed", "anim")),
            Map.entry("free", Set.of("who")),
            Map.entry("wait", Set.of("who", "seconds")),
            Map.entry("view", Set.of("view")),
            Map.entry("do", Set.of("do")));

    static String act(JsonObject cue) {
        return cue.has("act") ? cue.get("act").getAsString() : "";
    }

    /** Not silence for some time, but until somebody is done. */
    static boolean until(JsonObject cue) {
        return act(cue).equals("wait") && cue.has("who");
    }

    static boolean pause(JsonObject cue) {
        return act(cue).equals("wait") && !cue.has("who");
    }

    /** Is one of these remarks. */
    static boolean is(String path) {
        return path.matches(".*acts\\[\\d+]");
    }

    /** Whether the field means something for what is done; for anything else it is always true. */
    static boolean fits(JsonObject o, String field) {
        Set<String> all = o.has("act") ? OF.get(act(o)) : null;
        return all == null || field.equals("at") || all.contains(field);
    }

    /** Whether the field is offered: a place, or somebody, and not both. */
    static boolean open(JsonObject o, String field) {
        if (!o.has("act")) return true;
        if (act(o).equals("wait") && !field.equals("at")) return field.equals(o.has("who") ? "who" : "seconds");
        if (act(o).equals("face") && field.equals("seconds")) return !o.has("stays");
        if (field.equals("stays")) return fits(o, field) && !o.has("seconds");
        boolean aimed = o.has("pos") || o.has("anchor");
        return fits(o, field) && !(field.equals("to") && aimed) && !(field.equals("pos") && o.has("to"));
    }

    /** What it was before may have left fields that say nothing now. */
    static void fit(JsonObject o) {
        for (Piece p : FIELDS.get("cue")) if (o.has(p.name()) && !fits(o, p.name())) o.remove(p.name());
    }
}
