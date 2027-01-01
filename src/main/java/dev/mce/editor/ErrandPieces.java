package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** What a character does in the world (D118); same notation as {@link Pieces}. */
final class ErrandPieces {
    private ErrandPieces() {}

    /** Both begin with a thing that is shown in the world. */
    static final String FETCH = "errand_fetch", TAKE = "errand_take";

    /** With those of the hands: both are what characters do. */
    static final List<Piece> ACTIONS = java.util.stream.Stream.of(
                    HandPieces.ACTIONS, // not Pieces.join: it would wait for these here
                    ChatPieces.ACTIONS,
                    List.of(
                            p("apart", "{'type':'together','how':'apart'}"),
                            p("errand", "{'type':'errand','npc':'@npc','steps':[{'how':'player'}]}"),
                            p(FETCH, "{'type':'errand','npc':'@npc','steps':[{'how':'take','pos':[0,0,0]},{'how':'give'}]}"),
                            p(TAKE, "{'type':'errand','npc':'@npc','steps':[{'how':'take','pos':[0,0,0]}]}"),
                            p("errand_give", "{'type':'errand','npc':'@npc','steps':[{'how':'give'}]}"),
                            p("errand_off", "{'type':'errand','npc':'@npc','on':false}")))
            .flatMap(List::stream)
            .toList();

    static final List<Piece> STEPS = List.of(
            p("step_player", "{'how':'player'}"),
            p("step_say", "{'how':'go','say':'@text','seconds':2}"),
            p("step_anim", "{'how':'go','anim':'mce:look_around','seconds':4}"),
            p("step_take", "{'how':'take','pos':[0,0,0]}"),
            p("step_give", "{'how':'give'}"),
            p("step", "{'how':'go','pos':[0,0,0]}"));

    static final Piece HOW = p("how", "'auto'");

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:errand",
            List.of(
                    p("on", "false"),
                    p("anchor", "'@anchor'"),
                    p("steps", "[{'how':'player'}]"),
                    p("speed", "0.8"),
                    p("again", "true"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "step",
            List.of(
                    HOW,
                    p("pos", "[0,0,0]"),
                    p("item", "'minecraft:book'"),
                    p("anim", "'mce:look_around'"),
                    p("turn", "0"),
                    p("seconds", "5"),
                    p("say", "'@text'"),
                    p("do", "[{'type':'message','text':'@text'}]")));
}
