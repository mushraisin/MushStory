package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Blocks that come loose (D289); same notation as {@link Pieces}. */
final class LoosePieces {
    private LoosePieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("loose", "{'type':'loose','name':'my_thing','anchor':'@anchor','from':[3,0,0],'to':[3,0,0]}"),
            p("loose_rope", "{'type':'loose','name':'my_lamp','anchor':'@anchor','from':[3,4,0],'to':[3,4,0],'holds':'rope'}"),
            p("loose_door", "{'type':'loose','name':'my_gate','anchor':'@anchor','from':[3,0,0],'to':[3,2,1],'holds':'door'}"),
            p("loose_off", "{'type':'loose','off':true}"),
            p("shove", "{'type':'shove','anchor':'@anchor'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:loose",
            List.of(
                    p("name", "power_name", "'my_thing'"),
                    p("from", "mover_from", "[3,0,0]"),
                    p("to", "mover_to", "[3,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("block", "loose_block", "'minecraft:barrel'"),
                    p("holds", "loose_holds", "'rope'"),
                    p("hook", "loose_hook", "[3,6,0]"),
                    p("push", "loose_push", "[6,0,0]"),
                    p("speed", "loose_speed", "8"),
                    p("drag", "loose_drag", "false"),
                    p("harm", "loose_harm", "6"),
                    p("goal", "loose_goal", "[6,0,0]"),
                    p("back", "loose_back", "false"),
                    p("lasts", "power_lasts", "60"),
                    p("then", "[{'type':'message','text':'@text'}]"),
                    p("off", "power_off", "true")),
            "action:shove",
            List.of(
                    p("name", "shove_name", "'my_thing'"),
                    p("at", "power_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("radius", "power_radius", "16"),
                    p("speed", "loose_speed", "15"),
                    p("pull", "shove_pull", "true"),
                    p("lift", "shove_lift", "0.6"),
                    p("puff", "shove_puff", "false")));
}
