package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** What holds at a place, and where one comes back to (D181); same notation as {@link Pieces}. */
final class GroundPieces {
    private GroundPieces() {}

    private static final String WIDE = "'shape':{'sphere':{'center':[0,0,0],'radius':8}}";

    static final List<Piece> ACTIONS = List.of(
            p("zone_calm", "{'type':'zone'," + WIDE + ",'fight':false,'monsters':false}"),
            p("zone_whole", "{'type':'zone'," + WIDE + ",'break':false,'build':false}"),
            p("zone_in", "{'type':'zone'," + WIDE + ",'leave':false}"),
            p("zone_out", "{'type':'zone'," + WIDE + ",'enter':false}"),
            p("zone_off", "{'type':'zone','on':false}"),
            p("revive", "{'type':'revive','anchor':'@anchor'}"),
            p("revive_off", "{'type':'revive','on':false}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:zone",
            Piece.join(
                    List.of(
                            p("shape", "zone_shape", "{'sphere':{'center':[0,0,0],'radius':8}}"),
                            p("break", "false"),
                            p("build", "zone_build", "false"),
                            p("use", "zone_use", "false"),
                            p("fight", "zone_fight", "false"),
                            p("harm", "zone_harm", "false"),
                            p("monsters", "false"),
                            p("enter", "zone_enter", "false"),
                            p("leave", "zone_leave", "false"),
                            p("text", "'@text'"),
                            p("name", "zone_name", "'my_place'"),
                            p("anchor", "'@anchor'"),
                            p("on", "false")),
                    ConditionPieces.of("require")),
            "action:revive",
            List.of(
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("then", "[{'type':'message','text':'@text'}]"),
                    p("on", "false")));
}
