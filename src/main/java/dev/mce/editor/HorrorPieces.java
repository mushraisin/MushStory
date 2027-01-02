package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** A place that is not at rest, screens and figures (D284 to D286); same notation as {@link Pieces}. */
final class HorrorPieces {
    private HorrorPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("haunt", "{'type':'haunt','name':'my_haunt','anchor':'@anchor'}"),
            p("haunt_once", "{'type':'haunt','anchor':'@anchor','every':0,'does':['knocks','doors']}"),
            p("haunt_off", "{'type':'haunt','off':true}"),
            p("tape", "{'type':'tape','name':'my_tape','anchor':'@anchor','eye':[3,3,0],'aim':[8,1,0]}"),
            p("tape_past", "{'type':'tape','name':'my_tape','anchor':'@anchor','live':false,'eye':[3,3,0],'aim':[8,1,0],'npc':'@npc','way':[[6,0,0]]}"),
            p("tape_off", "{'type':'tape','off':true}"),
            p("dolls", "{'type':'dolls','name':'my_dolls','anchor':'@anchor','npc':'@npc','material':'minecraft:white_concrete','points':[[3,0,-1],[3,0,1]]}"),
            p("dolls_near", "{'type':'dolls','name':'my_dolls','anchor':'@anchor','npc':'@npc','points':[[6,0,-1],[6,0,1]],'turns':'body','shifts':true,'near':5}"),
            p("dolls_off", "{'type':'dolls','off':true}"));

    private static final Piece THEN = p("then", "[{'type':'message','text':'@text'}]");

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:haunt",
            List.of(
                    p("name", "power_name", "'my_haunt'"),
                    p("at", "power_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("radius", "power_radius", "16"),
                    p("does", "haunt_does", "['doors','knocks']"),
                    p("every", "haunt_every", "20"),
                    p("grows", "haunt_grows", "true"),
                    p("things", "haunt_things", "['minecraft:book']"),
                    p("harm", "haunt_harm", "2"),
                    p("lasts", "power_lasts", "60"),
                    THEN,
                    p("off", "power_off", "true")),
            "action:tape",
            List.of(
                    p("name", "power_name", "'my_tape'"),
                    p("at", "power_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("turn", "gun_turn", "90"),
                    p("look", "gun_look", "'monitor'"),
                    p("eye", "tape_eye", "[3,3,0]"),
                    p("aim", "tape_aim", "[8,1,0]"),
                    p("live", "tape_live", "false"),
                    p("length", "tape_length", "30"),
                    p("tone", "tape_tone", "'green'"),
                    p("npc", "tape_npc", "'@npc'"),
                    p("way", "tape_way", "[[6,0,0]]"),
                    p("anim", "'mce:statue_stand'"),
                    p("looks", "tape_looks", "5"),
                    THEN,
                    p("off", "power_off", "true")),
            "action:dolls",
            List.of(
                    p("name", "power_name", "'my_dolls'"),
                    p("points", "dolls_points", "[[3,0,0]]"),
                    p("anchor", "'@anchor'"),
                    p("turn", "gun_turn", "90"),
                    p("npc", "'@npc'"),
                    p("material", "'minecraft:stone'"),
                    p("poses", "['mce:statue_stand','mce:statue_point']"),
                    p("turns", "dolls_turns", "'body'"),
                    p("shifts", "dolls_shifts", "true"),
                    p("near", "dolls_near", "5"),
                    p("count", "dolls_count", "3"),
                    p("lasts", "power_lasts", "60"),
                    THEN,
                    p("off", "power_off", "true")));
}
