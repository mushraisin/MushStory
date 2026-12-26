package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** A rest by the fire and how close somebody is (D104); same notation as {@link Pieces}. */
final class CampPieces {
    private CampPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("camp", "{'type':'camp','people':[{'npc':'@npc'}]}"),
            p("bond", "{'type':'bond','npc':'@npc','add':15}"),
            p("bond_less", "{'type':'bond','npc':'@npc','add':-15}"),
            p(
                    "bond_by",
                    "{'type':'check','if':{'op':'>=','args':[{'fn':'bond','npc':'@npc'},50]},'then':[{'type':'message','text':'@text'}],'else':[{'type':'message','text':'@text'}]}"),
            p("once", "{'type':'once','do':[{'type':'message','text':'@text'}]}"),
            p("once_day", "{'type':'once','often':'day','do':[{'type':'message','text':'@text'}]}"));

    /** What it is called to be so close to somebody (D176). */
    static final List<Piece> TIES = List.of(p("tie", "{'from':50,'name':'@text'}"));

    static final Piece GUEST = p("guest", "{'npc':'@npc'}");

    /** What may happen while the player sleeps. */
    static final List<Piece> NIGHT = List.of(
            p("night_quiet", "{'hour':2,'do':[{'type':'message','text':'@text'}]}"),
            p("night_wakes", "{'hour':3,'wakes':true,'do':[{'type':'message','text':'@text'}]}"),
            p("night_talk", "{'hour':1,'do':[{'type':'dialogue','dialogue':'@dialogue'}]}"),
            p("night_scene", "{'hour':4,'wakes':true,'do':[{'type':'scene','scene':'@scene'}]}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:camp",
            List.of(
                    p("on", "false"),
                    p("people", "[{'npc':'@npc'}]"),
                    p("anchor", "'@anchor'"),
                    p("pos", "[0,0,0]"),
                    p("hour", "22"),
                    p("until", "7"),
                    p("sleep", "false"),
                    p("wait", "false"),
                    p("night", "[{'hour':3,'wakes':true,'do':[{'type':'message','text':'@text'}]}]"),
                    p("slept", "[{'type':'message','text':'@text'}]"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "action:bond",
            List.of(p("add", "15"), p("set", "50"), p("often", "'once'"), p("quiet", "true")),
            "action:once",
            List.of(p("often", "'day'"), p("else", "[{'type':'message','text':'@text'}]")),
            "ties",
            List.of(p("start", "10"), p("names", "[{'from':0,'name':'@text'},{'from':50,'name':'@text'}]")),
            "tie",
            List.of(p("from", "50")));
}
