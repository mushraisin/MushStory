package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Ready nodes of a dialogue and what each may have; same notation as {@link Pieces}. */
final class NodePieces {
    private NodePieces() {}

    static final List<Piece> ALL = List.of(
            p("line", "{'id':'@id','type':'line','text':'@text','next':'end'}"),
            p(
                    "choice",
                    "{'id':'@id','type':'choice','options':[{'text':'@text','next':'end'},{'text':'@text','next':'end'}]}"),
            p(
                    "choice",
                    "choice_head",
                    "{'id':'@id','type':'choice','options':[{'by':'nod','next':'end'},{'by':'shake','next':'end'},{'by':'silent','next':'end'}]}"),
            p(
                    "choice",
                    "choice_vote",
                    "{'id':'@id','type':'choice','vote':{'time':400,'tie':'random'},'options':[{'text':'@text','next':'end'},{'text':'@text','next':'end'}]}"),
            p("end", "{'id':'@id','type':'end'}"),
            p("set", "{'id':'@id','type':'set','var':'@variable','value':true,'next':'end'}"),
            p("give", "{'id':'@id','type':'give','item':'minecraft:bread','count':1,'next':'end'}"),
            p("wait", "{'id':'@id','type':'wait','ticks':20,'next':'end'}"),
            p("act", "act_mime", "{'id':'@id','type':'act','acts':[{'act':'go','who':'@npc','to':'player'}],'next':'end'}"),
            p(
                    "until",
                    "{'id':'@id','type':'until','when':{'fn':'has_item','item':'minecraft:lantern'},'next':'end'}"),
            p("quest", "{'id':'@id','type':'quest','quest':'@quest','action':'start','next':'end'}"),
            p("scene", "{'id':'@id','type':'scene','scene':'@scene','next':'end'}"),
            p(
                    "branch",
                    "{'id':'@id','type':'branch','cases':[{'if':{'op':'==','args':[{'fn':'quest_state','id':'@quest'},'completed']},'next':'end'}],'else':'end'}"),
            p("reveal", "{'id':'@id','type':'reveal','npc':'@npc','next':'end'}"),
            p("lead", "{'id':'@id','type':'lead','npc':'@npc','path':[[0,0,5]],'next':'end'}"),
            p("teleport", "{'id':'@id','type':'teleport','pos':[0,0,0],'anchor':'@anchor','next':'end'}"),
            p("camera", "talk_camera", "{'id':'@id','type':'camera','view':'face','next':'end'}"),
            p("animation", "{'id':'@id','type':'animation','target':'player','anim':'mce:wave','next':'end'}"),
            p("do", "do_actions", "{'id':'@id','type':'do','do':[{'type':'title','text':'@text'}],'next':'end'}"),
            p("sound", "{'id':'@id','type':'sound','sound':'minecraft:block.bell.use','next':'end'}"),
            p("spawn", "{'id':'@id','type':'spawn','npc':'@npc','actor':'@id','pos':[2,0,0],'next':'end'}"),
            p("despawn", "{'id':'@id','type':'despawn','actor':'@spawned','next':'end'}"),
            p("checkpoint", "{'id':'@id','type':'checkpoint','name':'@id','next':'end'}"));

    /** Other words of a line. */
    static final Piece OTHER =
            p("other_words", "{'if':{'op':'>=','args':[{'fn':'bond','npc':'@npc'},50]},'text':'@text'}");

    /** Just words, one after another. */
    static final List<Piece> WORDS = List.of(p("words", "words_more", "'@text'"));

    /** What a player can answer: with words, or with the head (D123). */
    static final List<Piece> OPTIONS = List.of(
            p("option", "{'text':'@text','next':'end'}"),
            p("option_nod", "{'by':'nod','next':'end'}"),
            p("option_shake", "{'by':'shake','next':'end'}"),
            p("option_away", "{'by':'away','next':'end'}"),
            p("option_silent", "{'by':'silent','next':'end'}"));

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry(
                    "option",
                    Piece.join(
                            List.of(
                                    p("text", "'@text'"),
                                    p("by", "'nod'"),
                                    p("consequences", "[{'type':'give','item':'minecraft:bread','count':1}]"),
                                    p("once", "true"),
                                    p("icon", "'minecraft:bread'"),
                                    p("showDisabled", "true"),
                                    p("disabledReason", "'@text'")),
                            ConditionPieces.of("require"))),
            Map.entry(
                    "node:line",
                    List.of(
                            p("speaker", "'@npc'"),
                            p("to", "line_to", "'player'"),
                            p("acts", "[{'act':'wait','at':1,'seconds':0.8}]"),
                            p("anim", "'mce:nod'"),
                            p("mood", "'happy'"),
                            p(
                                    "instead",
                                    "[{'if':{'op':'>=','args':[{'fn':'bond','npc':'@npc'},50]},'text':'@text'}]"),
                            p("introduce", "true"),
                            p("ticks", "60"),
                            p("portrait", "'neutral'"),
                            p("voice", "'minecraft:entity.villager.ambient'"))),
            Map.entry(
                    "other_words",
                    List.of(
                            p("mood", "'happy'"),
                            p("anim", "'mce:nod'"),
                            p("voice", "'minecraft:entity.villager.ambient'"),
                            p("acts", "[{'act':'wait','at':1,'seconds':0.8}]"))),
            Map.entry(
                    "node:choice",
                    List.of(
                            p("prompt", "'@text'"),
                            p("timeout", "200"),
                            p("timeoutNext", "'end'"),
                            p("signs", "'mirror'"),
                            p("vote", "{'time':400,'tie':'random'}"))),
            Map.entry(
                    "node:until",
                    List.of(
                            p("npc", "until_npc", "'@npc'"),
                            p("says", "until_says", "['@text']"),
                            p("every", "until_every", "20"),
                            p("timeout", "until_timeout", "600"),
                            p("timeoutNext", "until_next", "'end'"))),
            Map.entry("node:set", List.of(p("op", "'='"))),
            Map.entry("node:give", List.of(p("take", "true"))),
            Map.entry("node:do", List.of(p("wait", "true"))),
            Map.entry("node:scene", List.of(p("wait", "false"))),
            Map.entry(
                    "node:lead",
                    List.of(p("anchor", "'@anchor'"), p("speed", "1.0"), p("distance", "6.0"), p("wait", "true"))),
            Map.entry("node:camera", List.of(p("npc", "'@npc'"), p("blend", "10"))),
            Map.entry("node:animation", List.of(p("wait", "true"))),
            Map.entry("node:sound", List.of(p("category", "'sfx'"), p("volume", "1.0"))),
            Map.entry("node:quest", List.of(p("objective", "'goal'"))),
            Map.entry("node:teleport", List.of(p("anchor", "'@anchor'"), p("rot", "[0,0,0]"))),
            Map.entry("node:end", List.of(p("ending", "'@ending'"))));

    /** Who has come during this dialogue. */
    static List<Suggest.Option> spawned(DocTree tree) {
        List<Suggest.Option> out = new ArrayList<>();
        if (!tree.doc.has("nodes")) return out;
        for (JsonElement e : tree.doc.getAsJsonArray("nodes")) {
            JsonObject n = e.getAsJsonObject();
            if (n.has("type") && n.get("type").getAsString().equals("spawn"))
                out.add(new Suggest.Option(
                        n.get("actor").getAsString(), n.get("npc").getAsString()));
        }
        return out;
    }

    /** The first of them, or a name for one to come. */
    static String first(DocTree tree) {
        List<Suggest.Option> all = spawned(tree);
        return all.isEmpty() ? "somebody" : all.get(0).value();
    }

    /** The parts of a dialogue with what is said in them. */
    static List<Suggest.Option> nodes(DocTree tree) {
        List<Suggest.Option> out = new ArrayList<>();
        if (!tree.doc.has("nodes")) return out;
        for (JsonElement e : tree.doc.getAsJsonArray("nodes")) {
            JsonObject n = e.getAsJsonObject();
            String line = n.has("text") ? tree.text.getOrDefault(DialogueGraph.text(n, "text"), "") : NodeWords.type(n);
            out.add(new Suggest.Option(DialogueGraph.text(n, "id"), line));
        }
        return out;
    }
}
