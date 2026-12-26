package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** What happens only while nobody looks (D112); same notation as {@link Pieces}. */
final class UnseenPieces {
    private UnseenPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p(
                    "statue",
                    "{'type':'statue','npc':'@npc','material':'minecraft:stone','caught':[{'type':'message','text':'@text'}]}"),
            p("statue_blinks", "{'type':'statue','npc':'@npc','blinks':6}"),
            p("statue_off", "{'type':'statue','npc':'@npc','on':false}"),
            p("unseen_shut", "{'type':'unseen','name':'door','does':'shut'}"),
            p("unseen_open", "{'type':'unseen','name':'door','does':'open'}"),
            p("unseen_move", "{'type':'unseen','name':'moves','does':'move','anchor':'@anchor','times':0,'delay':4}"),
            p("unseen_turn", "{'type':'unseen','name':'turns','does':'turn','anchor':'@anchor','times':0}"),
            p(
                    "unseen_swap",
                    "{'type':'unseen','name':'swap','does':'swap','anchor':'@anchor','block':'minecraft:soul_lantern'}"),
            p(
                    "unseen",
                    "{'type':'unseen','name':'unseen','anchor':'@anchor','then':[{'type':'message','text':'@text'}]}"),
            p("unseen_off", "{'type':'unseen','name':'door','on':false}"));

    /** One more pose of a statue. */
    static final List<Piece> POSES = List.of(p("statue_pose", "'mce:statue_point'"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:unseen",
            List.of(
                    p("on", "false"),
                    p("name", "'door'"),
                    p("does", "'shut'"),
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("to", "[1,0,0]"),
                    p("block", "'minecraft:soul_lantern'"),
                    p("near", "16"),
                    p("delay", "3"),
                    p("times", "0"),
                    p("sound", "'minecraft:block.wooden_door.close'"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "action:statue",
            List.of(
                    p("on", "false"),
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("material", "'minecraft:stone'"),
                    p("poses", "['mce:statue_stand','mce:statue_point','mce:statue_reach']"),
                    p("speed", "1.3"),
                    p("blinks", "6"),
                    p("dark", "false"),
                    p("seconds", "120"),
                    p("caught", "[{'type':'message','text':'@text'}]"),
                    p("then", "[{'type':'message','text':'@text'}]")));
}
