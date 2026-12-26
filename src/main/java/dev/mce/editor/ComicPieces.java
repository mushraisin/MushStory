package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Comics (D108); same notation as {@link Pieces}. */
final class ComicPieces {
    private ComicPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("comic", "{'type':'comic','panels':[{'size':'wide'},{},{'size':'row'}]}"),
            p("comic_page", "{'type':'comic','panels':[{'size':'page'}]}"));

    static final List<Piece> PANELS = List.of(
            p("panel", "{}"), p("panel", "panel_wide", "{'size':'wide'}"), p("panel", "panel_row", "{'size':'row'}"));

    static final List<Piece> WORDS = List.of(
            p("words", "{'text':'@text','at':[0.3,0.2],'to':[0.5,0.5]}"),
            p("words", "words_box", "{'text':'@text','kind':'box'}"),
            p("words", "words_boom", "{'text':'@text','kind':'boom','at':[0.5,0.5]}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:comic",
            List.of(
                    p("panels", "[{}]"),
                    p("style", "comic_style", "'ink'"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "panel",
            List.of(
                    p("picture", "'mystory:mce/pictures/shot.png'"),
                    p("size", "'wide'"),
                    p("words", "[{'text':'@text'}]"),
                    p("sound", "'minecraft:block.bell.use'"),
                    p("shake", "0.5"),
                    p("turn", "true"),
                    p("zoom", "1.5"),
                    p("shift", "[0,0]")),
            "comic_words",
            List.of(p("kind", "'think'"), p("at", "[0.3,0.2]"), p("to", "[0.5,0.5]")));
}
