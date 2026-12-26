package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Everybody is somewhere else without the way (D169); same notation as {@link Pieces}. */
final class JourneyPieces {
    private JourneyPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("travel", "{'type':'skip','anchor':'@anchor'}"),
            p("skip", "{'type':'skip','text':'@text','anchor':'@anchor','with':[{'npc':'@npc'}]}"),
            p("skip_time", "{'type':'skip','text':'@text','hour':21}"),
            p("stand", "{'type':'stand','npc':'@npc','anchor':'@anchor'}"),
            p("stand_more", "{'type':'stand','npc':'@npc','how':'more','anchor':'@anchor'}"),
            p("stand_away", "{'type':'stand','npc':'@npc','how':'away'}"));

    private static final List<Piece> STAND = List.of(
            p("npc", "'@npc'"),
            p("anchor", "'@anchor'"),
            p("pos", "[0,0,0]"),
            p("turn", "0"),
            p("anim", "'mce:lean_wall'"),
            p("how", "stand_how", "'away'"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:skip",
            List.of(
                    p("text", "'@text'"),
                    p("sub", "'@text'"),
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("turn", "0"),
                    p("with", "[{'npc':'@npc'}]"),
                    p("hour", "21"),
                    p("weather", "'rain'"),
                    p("dark", "6.0"),
                    p("fade", "2.0"),
                    p("all", "false"),
                    p("look", "'dark'"),
                    p("do", "[]"),
                    p("then", "[]")),
            "action:stand",
            STAND,
            "with",
            List.of(p("fellow", "{'npc':'@npc'}")),
            "fellow",
            STAND);

    /** What "how" can be here, or null when it is something else. */
    static String how(DocTree.Row r, String type) {
        return type.equals("stand") || r.path().matches(".*\\.with\\[\\d+]\\.how") ? "here more away" : null;
    }
}
