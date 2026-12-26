package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Large names, memories and credits (D107); same notation as {@link Pieces}. */
final class ReelPieces {
    private ReelPieces() {}

    private static final Piece LOOK = p("look", "reel_look", "{'as':'carved'}");

    static final List<Piece> ACTIONS = List.of(
            p("title_wall", "{'type':'title','text':'@text','ticks':120,'look':{'as':'wall'}}"),
            p("title_world", "{'type':'title','text':'@text','ticks':120,'look':{'as':'world'}}"),
            p("moment", "{'type':'moment','text':'@text'}"),
            p("previously", "{'type':'previously'}"),
            p(
                    "credits",
                    "{'type':'credits','lines':[{'name':'@text','role':'@text'},{'npc':'@npc','role':'@text'},{'name':'@text'}]}"));

    static final List<Piece> LINES = List.of(
            p("credit", "{'npc':'@npc','role':'@text'}"),
            p("credit", "credit_words", "{'name':'@text','text':'@text'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:title",
            List.of(LOOK),
            "action:moment",
            List.of(
                    p("picture", "'mystory:mce/pictures/shot.png'"),
                    p("after", "20"),
                    p("kind", "moment_kind_field", "'courage'"),
                    p("lasts", "moment_lasts", "0")),
            "action:previously",
            List.of(p("title", "'@text'"), p("last", "6"), LOOK, p("then", "[{'type':'message','text':'@text'}]")),
            "action:credits",
            List.of(
                    p("lines", "[{'npc':'@npc','role':'@text'}]"),
                    p("speed", "1.5"),
                    LOOK,
                    p("then", "[{'type':'message','text':'@text'}]")),
            "credit",
            List.of(
                    p("npc", "'@npc'"),
                    p("name", "'@text'"),
                    p("role", "'@text'"),
                    p("text", "'@text'"),
                    p("move", "'mce:wave'")),
            "wall_look",
            List.of(p("as", "'carved'"), p("wall", "'minecraft:stone_bricks'"), p("letters", "'minecraft:glowstone'")),
            "titles",
            List.of(LOOK, p("previously", "60"), p("last", "6")));
}
