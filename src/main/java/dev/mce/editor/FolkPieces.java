package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Characters who belong together (D281); same notation as {@link Pieces}. */
final class FolkPieces {
    private FolkPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("standing_up", "{'type':'standing','folk':'@folk','add':10}"),
            p("standing_down", "{'type':'standing','folk':'@folk','add':-10}"),
            p("standing_set", "{'type':'standing','folk':'@folk','set':50}"),
            p("standing_hush", "{'type':'standing','folk':'@folk','hush':true}"));

    /** Elements of the lists in the document itself. */
    private static final Map<String, List<Piece>> LISTS = Map.of(
            "members", List.of(p("member", "'@npc'")),
            "steps", List.of(p("folk_step", "{'from':50,'name':'@text'}")),
            "deeds",
            List.of(
                    p("deed_hit", "{'to':'hit','much':-15,'says':'@text'}"),
                    p("deed_steals", "{'to':'steals','much':-10,'says':'@text'}"),
                    p("deed_breaks", "{'to':'breaks','much':-3,'says':'@text'}"),
                    p("deed_kills", "{'to':'kills','much':-40,'says':'@text'}"),
                    p("deed_helps", "{'to':'helps','much':10,'says':'@text'}"),
                    p("deed_gift", "{'to':'gift','item':'minecraft:bread','much':5,'says':'@text'}")),
            "others", List.of(p("folk_friends", "{'folk':'@folk','share':0.5}"), p("folk_enemies", "{'folk':'@folk','share':-0.5}")),
            "lines", List.of(p("folk_line", "{'text':'@text'}")),
            "chats", List.of(p("folk_chat", "{'says':['@text','@text']}")),
            "says", List.of(p("said", "'@text'")));

    /** Null where the list is none of these. */
    static List<Piece> elements(DocTree tree, String path) {
        if (!tree.kind.equals("folk") || !path.matches("members|steps|deeds|others|lines|chats|chats\\[\\d+]\\.says")) return null;
        return LISTS.get(path.substring(path.lastIndexOf('.') + 1));
    }

    /** What an object of the document is, or null. */
    static String context(DocTree tree, String path) {
        if (!tree.kind.equals("folk")) return null;
        for (String list : new String[] {"steps", "deeds", "others", "lines", "chats"})
            if (path.matches(list + "\\[\\d+]")) return "folk_" + list.substring(0, list.length() - 1);
        return null;
    }

    private static final List<Piece> BETWEEN = Piece.join(List.of(p("from", "folk_from", "50"), p("to", "folk_to", "40")), Pieces.condition("require"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "doc:folk",
            List.of(
                    p("about", "folk_about", "'@text'"),
                    p("color", "'#4f7a57'"),
                    p("item", "folk_item", "'minecraft:bread'"),
                    p("members", "folk_members", "['@npc']"),
                    p("start", "folk_start", "50"),
                    p("steps", "folk_steps", "[{'from':0,'name':'@text'},{'from':50,'name':'@text'}]"),
                    p("deeds", "folk_deeds", "[{'to':'hit','much':-15,'says':'@text'}]"),
                    p("news", "folk_news", "'by_word'"),
                    p("late", "folk_late", "60"),
                    p("caught", "folk_caught", "[{'type':'message','text':'@text'}]"),
                    p("others", "folk_others", "[{'folk':'@folk','share':0.5}]"),
                    p("lines", "folk_lines", "[{'text':'@text'}]"),
                    p("chats", "folk_chats", "[{'says':['@text','@text']}]"),
                    p("common", "folk_common", "true"),
                    p("shown", "folk_shown", "false")),
            "folk_step",
            List.of(p("talks", "folk_talks", "false"), p("says", "folk_shuns", "'@text'"), p("prices", "folk_prices", "80"), p("then", "[{'type':'message','text':'@text'}]")),
            "folk_deed",
            Piece.join(
                    List.of(p("item", "'minecraft:bread'"), p("much", "-10"), p("says", "folk_says", "'@text'"), p("often", "'once'")),
                    Pieces.condition("require")),
            "folk_other", List.of(p("share", "0.5")),
            "folk_line", BETWEEN,
            "folk_chat", BETWEEN,
            "action:standing",
            List.of(p("add", "10"), p("set", "50"), p("quiet", "true"), p("hush", "true"), p("often", "'once'")));

    /** The words a line may have, or "". */
    static String closed(DocTree tree, DocTree.Row r) {
        if (!tree.kind.equals("folk")) return "";
        if (r.path().equals("news")) return "at_once by_word";
        return r.path().matches("deeds\\[\\d+]\\.to") ? "hit steals breaks kills helps gift" : "";
    }

    /** What an id names, or "" where it is as anywhere else. */
    static String source(DocTree tree, DocTree.Row r) {
        if ("folk".equals(r.key())) return "folk";
        if (!tree.kind.equals("folk")) return "";
        return r.path().startsWith("members[") ? "npc" : r.path().matches("deeds\\[\\d+]\\.item") ? "item_or_tag" : "";
    }
}
