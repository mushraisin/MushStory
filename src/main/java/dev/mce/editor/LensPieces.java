package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Things one looks through (D115); same notation as {@link Pieces}. */
final class LensPieces {
    private LensPieces() {}

    private static final String FOUND = "'do':[{'type':'message','text':'@like_mce.recipe.camera.seen'}]";

    static final List<Piece> ACTIONS = List.of(
            p("lens_night", "{'type':'lens','item':'mce:camcorder','minutes':8,'fuel':'mce:battery'}"),
            p(
                    "lens_hidden",
                    "{'type':'lens','item':'mce:camcorder','hidden':[{'npc':'@npc','anchor':'@anchor'," + FOUND
                            + "}]}"),
            p(
                    "lens_words",
                    "{'type':'lens','item':'mce:spirit_glass','hidden':[{'text':'@like_mce.recipe.camera.wall','anchor':'@anchor'}]}"),
            p("lens_living", "{'type':'lens','item':'mce:scanner','minutes':10,'fuel':'mce:battery'}"),
            p("lens_own", "{'type':'lens','item':'minecraft:spyglass','shows':'night','body':'none'}"),
            p("lens_off", "{'type':'lens','item':'mce:camcorder','on':false}"));

    /** Who or what is seen only through it. */
    static final List<Piece> HIDDEN = List.of(
            p("hidden_npc", "{'npc':'@npc'," + FOUND + "}"),
            p("hidden_words", "{'text':'@like_mce.recipe.camera.wall','anchor':'@anchor'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:lens",
            List.of(
                    p("on", "false"),
                    p("shows", "'night'"),
                    p("hidden", "[{'npc':'@npc'}]"),
                    p("body", "'camcorder'"),
                    p("color", "'#9cff90'"),
                    p("reach", "18"),
                    p("minutes", "8"),
                    p("fuel", "'mce:battery'"),
                    p("empty", "[{'type':'message','text':'@text'}]")),
            "hidden",
            List.of(
                    p("npc", "'@npc'"),
                    p("text", "'@text'"),
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("size", "0.5"),
                    p("color", "'#afc0c4'"),
                    p("do", "[{'type':'message','text':'@text'}]")));
}
