package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Mirrors, windows (D113) and corridors (D114) that are something else than they seem; same notation as {@link Pieces}. */
final class GlassPieces {
    private GlassPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("glass", "{'type':'glass','name':'mirror'}"),
            p(
                    "glass_guest",
                    "{'type':'glass','name':'mirror','guest':'@npc','then':[{'type':'message','text':'@text'}]}"),
            p("glass_other", "{'type':'glass','name':'mirror','shows':'other','npc':'@npc'}"),
            p("glass_late", "{'type':'glass','name':'mirror','shows':'late','late':1.5}"),
            p("glass_nobody", "{'type':'glass','name':'mirror','shows':'nobody'}"),
            p("glass_cracked", "{'type':'glass','name':'mirror','glass':'cracked'}"),
            p("glass_breaks", "{'type':'glass','name':'mirror','does':'breaks','looks':3}"),
            p("glass_writes", "{'type':'glass','name':'mirror','does':'writes','words':'@text','looks':3}"),
            p("glass_reaches", "{'type':'glass','name':'mirror','guest':'@npc','does':'reaches','looks':3}"),
            p("glass_room", "{'type':'glass','name':'mirror','room':'@anchor'}"),
            p(
                    "glass_window",
                    "{'type':'glass','name':'window','kind':'window','room':'@anchor','pos':[0,1,0],'wide':3,'tall':2}"),
            p("glass_off", "{'type':'glass','name':'mirror','on':false}"),
            p(
                    "corridor",
                    "{'type':'corridor','name':'corridor','walls':'minecraft:stone_bricks','rounds':[{'from':'minecraft:stone_bricks','to':'minecraft:cracked_stone_bricks'},{'unlit':true}]}"),
            p(
                    "corridor_mine",
                    "{'type':'corridor','name':'corridor','anchor':'@anchor','rounds':[{},{'unlit':true},{}]}"),
            p("corridor_endless", "{'type':'corridor','name':'corridor','anchor':'@anchor','endless':true}"),
            p("corridor_off", "{'type':'corridor','name':'corridor','on':false}"));

    /** One more time through a corridor. */
    static final List<Piece> ROUNDS = List.of(
            p("round", "{}"),
            p("round_unlit", "{'unlit':true}"),
            p("round_swap", "{'from':'minecraft:stone_bricks','to':'minecraft:mossy_stone_bricks'}"),
            p("round_build", "{'build':'@build'}"),
            p("round_do", "{'do':[{'type':'message','text':'@text'}]}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:glass",
            List.of(
                    p("on", "false"),
                    p("kind", "'mirror'"),
                    p("shows", "'late'"),
                    p("npc", "'@npc'"),
                    p("late", "1.5"),
                    p("guest", "'@npc'"),
                    p("room", "'@anchor'"),
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("turn", "90"),
                    p("wide", "2"),
                    p("tall", "3"),
                    p("glass", "'cracked'"),
                    p("border", "'plain'"),
                    p("frame", "'minecraft:dark_oak_planks'"),
                    p("looks", "2"),
                    p("does", "glass_does", "'breaks'"),
                    p("words", "glass_words", "'@text'"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "action:corridor",
            List.of(
                    p("on", "false"),
                    p("rounds", "[{},{'unlit':true}]"),
                    p("walls", "'minecraft:stone_bricks'"),
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("turn", "90"),
                    p("long", "16"),
                    p("wide", "3"),
                    p("tall", "3"),
                    p("endless", "true"),
                    p("dark", "false"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "round",
            List.of(
                    p("build", "'@build'"),
                    p("unlit", "true"),
                    p("from", "'minecraft:stone_bricks'"),
                    p("to", "'minecraft:mossy_stone_bricks'"),
                    p("do", "[{'type':'message','text':'@text'}]")));
}
