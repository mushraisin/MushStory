package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Somebody who looks for the player, places to hide and noises (D110); same notation as {@link Pieces}. */
final class HuntPieces {
    private HuntPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("vision_off", "{'type':'vision','on':false}"),
            p(
                    "hunt",
                    "{'type':'hunt','npc':'@npc','sees':14,'hears':8,'caught':[{'type':'message','text':'@like_mce.recipe.hunt.caught'}]}"),
            p("hunt_off", "{'type':'hunt','npc':'@npc','on':false}"),
            p("hide", "{'type':'hide','blocks':['minecraft:barrel'],'breath':8}"),
            p("hide_off", "{'type':'hide','on':false}"),
            p("handlight", "{'type':'handlight','item':'mce:flashlight','minutes':6,'fuel':'mce:battery'}"),
            p("handlight_own", "{'type':'handlight','item':'minecraft:torch','minutes':5}"),
            p("handlight_off", "{'type':'handlight','item':'mce:flashlight','on':false}"),
            p("noise", "{'type':'noise','anchor':'@anchor','loud':16}"));

    /** One more block to hide in. */
    static final List<Piece> BLOCKS = List.of(p("hiding", "'minecraft:composter'"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:hunt",
            List.of(
                    p("on", "false"),
                    p("path", "[[0,0,0],[6,0,0]]"),
                    p("anchor", "'@anchor'"),
                    p("sees", "14"),
                    p("hears", "8"),
                    p("speed", "1.2"),
                    p("looks", "false"),
                    p("seconds", "60"),
                    p("caught", "[{'type':'message','text':'@text'}]"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "action:hide",
            List.of(p("on", "false"), p("blocks", "['minecraft:barrel']"), p("breath", "8")),
            "action:handlight",
            List.of(
                    p("on", "false"),
                    p("shape", "'beam'"),
                    p("minutes", "6"),
                    p("fuel", "'mce:battery'"),
                    p("reach", "20"),
                    p("color", "'#ffb45a'"),
                    p("weak", "'contact'"),
                    p("empty", "[{'type':'message','text':'@text'}]")),
            "action:noise",
            List.of(
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("loud", "16"),
                    p("sound", "'minecraft:block.glass.break'")));
}
