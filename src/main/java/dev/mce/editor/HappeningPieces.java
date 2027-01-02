package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** A large event for everybody who is there (D277); same notation as {@link Pieces}. */
final class HappeningPieces {
    private HappeningPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p(
                    "happening",
                    "{'type':'happening','title':'@say_happening','anchor':'@anchor','at':[0,0,0],'start':60,'clock':{},"
                            + "'stages':[{'text':'@say_gather','goal':{'does':'mine','of':'#minecraft:logs','count':16}},"
                            + "{'text':'@say_stand','goal':{'does':'kill','count':10},'seconds':120,'late':'again'}],"
                            + "'then':[{'type':'message','text':'@say_held'}]}"),
            p("happening_off", "{'type':'happening','on':false}"));

    static final List<Piece> STAGES = List.of(
            p("stage_goal", "{'text':'@text','goal':{'does':'kill','count':10}}"),
            p("stage_time", "{'text':'@text','seconds':30}"),
            p("stage_scene", "{'scene':'@scene'}"),
            p("stage_signal", "{'text':'@text','goal':{'does':'signal','of':'my_signal','count':1,'grows':false}}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:happening",
            List.of(
                    p("title", "happening_title", "'@text'"),
                    p("at", "happening_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("reach", "happening_reach", "80"),
                    p("joins", "happening_joins", "false"),
                    p("start", "happening_start", "60"),
                    p("clock", "happening_clock", "{}"),
                    p("stages", "happening_stages", "[{'text':'@text','seconds':30}]"),
                    p("then", "[{'type':'message','text':'@text'}]"),
                    p("lost", "[{'type':'message','text':'@text'}]"),
                    p("name", "happening_name", "'my_event'"),
                    p("on", "false")),
            "stage",
            List.of(
                    p("text", "stage_text", "'@text'"),
                    p("goal", "stage_does", "{'does':'kill','count':10}"),
                    p("seconds", "stage_seconds", "60"),
                    p("late", "stage_late", "'again'"),
                    p("scene", "stage_plays", "'@scene'"),
                    p("loops", "stage_loops", "false"),
                    p("once", "stage_once", "[{'type':'signal','name':'my_signal'}]"),
                    p("do", "stage_each", "[{'type':'message','text':'@text'}]")),
            "shared_goal",
            List.of(
                    p("does", "goal_does", "'mine'"),
                    p("of", "goal_of", "'minecraft:zombie'"),
                    p("count", "goal_count", "10"),
                    p("grows", "goal_grows", "false")),
            "sky_clock",
            List.of(
                    p("block", "clock_block", "'minecraft:sea_lantern'"),
                    p("high", "clock_high", "8"),
                    p("up", "clock_up", "12")));
}
