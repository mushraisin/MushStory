package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Giving and asking for things (D117); same notation as {@link Pieces}. */
final class HandPieces {
    private HandPieces() {}

    private static final String THANKS = "'do':[{'type':'message','text':'@like_mce.recipe.gift.thanks'}]";

    static final List<Piece> ACTIONS = List.of(
            p("offer", "{'type':'offer','npc':'@npc','item':'minecraft:bread'}"),
            p(
                    "offer_story",
                    "{'type':'offer','npc':'@npc','item':'minecraft:clock','title':'@like_mce.recipe.gift.clock','text':'@like_mce.recipe.gift.words','must':true}"),
            p("ask", "{'type':'ask','npc':'@npc','wants':[{'item':'minecraft:bread'," + THANKS + "}]}"),
            p(
                    "ask_show",
                    "{'type':'ask','npc':'@npc','wants':[{'item':'minecraft:compass','keep':true,'mood':'surprised',"
                            + THANKS + "}]}"),
            p("ask_any", "{'type':'ask','npc':'@npc','takes':true,'other':[{'type':'message','text':'@text'}]}"),
            p("ask_off", "{'type':'ask','npc':'@npc','on':false}"));

    /** What is asked for. */
    static final List<Piece> WANTS = List.of(
            p("want", "{'item':'minecraft:bread'," + THANKS + "}"),
            p("want_show", "{'item':'minecraft:compass','keep':true,'mood':'surprised'}"),
            p("want_bad", "{'item':'minecraft:rotten_flesh','mood':'angry','do':[{'type':'message','text':'@text'}]}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:offer",
            List.of(
                    p("on", "false"),
                    p("count", "1"),
                    p("title", "'@text'"),
                    p("text", "'@text'"),
                    p("must", "true"),
                    p("looks", "false"),
                    p("seconds", "30"),
                    p("taken", "[{'type':'message','text':'@text'}]"),
                    p("refused", "[{'type':'message','text':'@text'}]")),
            "action:ask",
            List.of(
                    p("on", "false"),
                    p("wants", "[{'item':'minecraft:bread'}]"),
                    p("all", "true"),
                    p("takes", "true"),
                    p("roll", "'leather'"),
                    p("seconds", "30"),
                    p("other", "[{'type':'message','text':'@text'}]"),
                    p("refused", "[{'type':'message','text':'@text'}]"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "want",
            List.of(
                    p("count", "1"),
                    p("keep", "true"),
                    p("mood", "'happy'"),
                    p("do", "[{'type':'message','text':'@text'}]")));
}
