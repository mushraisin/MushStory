package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Keeping something whole while enemies come in waves (D270); same notation as {@link Pieces}. */
final class DefendPieces {
    private DefendPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p(
                    "defend",
                    "{'type':'defend','anchor':'@anchor','at':[0,0,0],'title':'@say_hold','health':100,'from':[[18,0,-8],[18,0,8]],"
                            + "'waves':[{'foes':[{'entity':'minecraft:zombie','count':3}]},{'foes':[{'entity':'minecraft:zombie','count':4},{'entity':'minecraft:spider','count':2}],'wait':200}],"
                            + "'then':[{'type':'message','text':'@say_held'}],'lost':[{'type':'message','text':'@say_fell'}]}"),
            p("defend_off", "{'type':'defend','on':false}"));

    static final List<Piece> WAVES = List.of(p("wave", "{'foes':[{'entity':'minecraft:zombie','count':4}],'wait':200}"));
    static final List<Piece> FOES = List.of(p("foe", "{'entity':'minecraft:skeleton','count':2}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:defend",
            List.of(
                    p("npc", "'@npc'"),
                    p("at", "defend_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("title", "defend_title", "'@text'"),
                    p("health", "defend_health", "100"),
                    p("mends", "defend_mends", "25"),
                    p("grows", "defend_grows", "false"),
                    p("from", "defend_from", "[[18,0,0]]"),
                    p("waves", "defend_waves", "[{'foes':[{'entity':'minecraft:zombie','count':3}]}]"),
                    p("then", "[{'type':'message','text':'@text'}]"),
                    p("lost", "[{'type':'message','text':'@text'}]"),
                    p("name", "defend_name", "'my_defence'"),
                    p("on", "false")),
            "wave",
            List.of(p("wait", "wave_wait", "200"), p("do", "[{'type':'message','text':'@text'}]")),
            "foe",
            List.of(p("count", "3"), p("item", "foe_hand", "'minecraft:iron_sword'")));
}
