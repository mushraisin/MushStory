package dev.mce.editor;

import static dev.mce.editor.Piece.p;
import java.util.List;
import java.util.Map;

/** What the game and other mods can do to a player (D201); same notation as {@link Pieces}. */
final class ForcePieces {
    private ForcePieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("push", "{'type':'push','up':8}"),
            p("push_away", "{'type':'push','up':6,'forward':12,'anchor':'@anchor'}"),
            p("potion", "{'type':'potion','potion':'minecraft:slow_falling','seconds':30}"),
            p("potion_off", "{'type':'potion','on':false}"),
            p("summon", "{'type':'summon','entity':'minecraft:zombie','count':3,'then':[{'type':'message','text':'@text'}]}"),
            p("summon_off", "{'type':'summon','on':false}"),
            p("command", "{'type':'command','run':'time set day'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:push",
            List.of(
                    p("up", "push_up", "8"),
                    p("forward", "push_forward", "12"),
                    p("anchor", "'@anchor'")),
            "action:potion",
            List.of(
                    p("potion", "'minecraft:slow_falling'"),
                    p("seconds", "potion_seconds", "30"),
                    p("power", "potion_power", "2"),
                    p("quiet", "potion_quiet", "true"),
                    p("on", "false")),
            "action:summon",
            List.of(
                    p("entity", "summon_entity", "'minecraft:zombie'"),
                    p("count", "summon_count", "3"),
                    p("anchor", "'@anchor'"),
                    p("radius", "summon_radius", "6"),
                    p("angry", "summon_angry", "false"),
                    p("then", "[{'type':'message','text':'@text'}]"),
                    p("name", "summon_name", "'my_wave'"),
                    p("on", "false")));
}
