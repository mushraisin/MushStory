package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Buildings that go between places (D279); same notation as {@link Pieces}. */
final class MoverPieces {
    private MoverPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("mover", "{'type':'mover','anchor':'@anchor','name':'my_lift','from':[4,0,-1],'to':[6,0,1],'stops':[{'move':[0,6,0]}],'calls':[]}"),
            p("mover_go", "{'type':'mover','name':'my_lift','stop':1}"),
            p("mover_off", "{'type':'mover','on':false}"));

    static final List<Piece> STOPS = List.of(p("mover_stop", "{'move':[0,6,0]}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:mover",
            List.of(
                    p("name", "mover_name", "'my_lift'"),
                    p("anchor", "'@anchor'"),
                    p("from", "mover_from", "[4,0,-1]"),
                    p("to", "mover_to", "[6,0,1]"),
                    p("hinge", "mover_hinge", "[5,0,0]"),
                    p("stops", "mover_stops", "[{'move':[0,6,0]}]"),
                    p("go", "mover_go_by", "'always'"),
                    p("stop", "mover_to_stop", "1"),
                    p("calls", "mover_calls", "[[4,1,0]]"),
                    p("rests", "mover_rests", "6"),
                    p("speed", "mover_speed", "5"),
                    p("round", "mover_round", "true"),
                    p("sound", "mover_sound", "'wood'"),
                    p("then", "[{'type':'message','text':'@text'}]"),
                    p("back", "mover_back", "[{'type':'message','text':'@text'}]"),
                    p("on", "false")),
            "mover_stop",
            List.of(p("move", "mover_move", "[0,6,0]"), p("turn", "mover_turn", "1"), p("tilt", "mover_tilt", "1")));
}
