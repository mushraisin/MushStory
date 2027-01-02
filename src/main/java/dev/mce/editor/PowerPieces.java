package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Places without weight, rays and shields (D282); same notation as {@link Pieces}. */
final class PowerPieces {
    private PowerPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("weightless", "{'type':'weightless','name':'my_air','anchor':'@anchor'}"),
            p("weightless_self", "{'type':'weightless','self':true,'lasts':15}"),
            p("weightless_off", "{'type':'weightless','off':true}"),
            p("ray", "{'type':'ray','name':'my_ray','anchor':'@anchor','from':[12,60,12]}"),
            p("ray_lifts", "{'type':'ray','name':'my_ray','anchor':'@anchor','from':[0,30,0],'width':4,'lifts':true,'color':'#ffe08a'}"),
            p("ray_seeks", "{'type':'ray','name':'my_ray','anchor':'@anchor','from':[0,50,0],'wander':16,'seeks':true,'harm':4,'color':'#ff6a5a'}"),
            p("ray_off", "{'type':'ray','off':true}"),
            p("dome", "{'type':'dome','name':'my_dome','anchor':'@anchor'}"),
            p("dome_cage", "{'type':'dome','name':'my_dome','anchor':'@anchor','inward':true,'players':true,'color':'#c79aff'}"),
            p("dome_off", "{'type':'dome','off':true}"),
            p("gun", "{'type':'gun','name':'my_gun','anchor':'@anchor'}"),
            p("gun_cannon", "{'type':'gun','name':'my_gun','anchor':'@anchor','look':'cannon','reload':3,'speed':45,'harm':30,'burst':4}"),
            p("gun_ray", "{'type':'gun','name':'my_gun','anchor':'@anchor','look':'ray','reload':1,'speed':0,'harm':12}"),
            p("gun_off", "{'type':'gun','off':true}"),
            p("effort", "{'type':'effort','name':'my_effort','anchor':'@anchor','points':[[-2,0,0],[2,0,0]],'need':2}"),
            p("effort_lever", "{'type':'effort','name':'my_effort','anchor':'@anchor','points':[[0,0,0]],'look':'lever','holds':4}"),
            p("effort_off", "{'type':'effort','off':true}"));

    private static final Piece THEN = p("then", "[{'type':'message','text':'@text'}]");

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:gun",
            List.of(
                    p("name", "power_name", "'my_gun'"),
                    p("at", "power_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("turn", "gun_turn", "90"),
                    p("look", "gun_look", "'cannon'"),
                    p("sweep", "gun_sweep", "180"),
                    p("reload", "gun_reload", "3"),
                    p("speed", "gun_speed", "40"),
                    p("harm", "gun_harm", "30"),
                    p("burst", "gun_burst", "4"),
                    p("item", "gun_item", "'minecraft:arrow'"),
                    p("seconds", "power_seconds", "4"),
                    p("lasts", "power_lasts", "30"),
                    p("used", "gun_used", "[{'type':'message','text':'@text'}]"),
                    THEN,
                    p("off", "power_off", "true")),
            "action:effort",
            List.of(
                    p("name", "power_name", "'my_effort'"),
                    p("points", "effort_points", "[[-2,0,0],[2,0,0]]"),
                    p("anchor", "'@anchor'"),
                    p("turn", "gun_turn", "90"),
                    p("look", "gun_look", "'lever'"),
                    p("text", "'@text'"),
                    p("need", "effort_need", "2"),
                    p("strict", "effort_strict", "true"),
                    p("holds", "effort_holds", "12"),
                    p("falls", "effort_falls", "false"),
                    p("lasts", "effort_lasts", "60"),
                    p("npc", "effort_npc", "'@npc'"),
                    p("mover", "effort_mover", "'my_lift'"),
                    p("lost", "effort_lost", "[{'type':'message','text':'@text'}]"),
                    THEN,
                    p("off", "power_off", "true")),
            "action:weightless",
            List.of(
                    p("name", "power_name", "'my_air'"),
                    p("at", "power_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("self", "power_self", "true"),
                    p("radius", "power_radius", "20"),
                    p("high", "power_high", "24"),
                    p("rise", "power_rise", "2"),
                    p("crumbs", "power_crumbs", "false"),
                    p("seconds", "power_seconds", "4"),
                    p("lasts", "power_lasts", "30"),
                    p("entered", "power_entered", "[{'type':'message','text':'@text'}]"),
                    THEN,
                    p("off", "power_off", "true")),
            "action:ray",
            List.of(
                    p("name", "power_name", "'my_ray'"),
                    p("at", "power_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("from", "ray_from", "[0,60,0]"),
                    p("width", "ray_width", "4"),
                    p("color", "power_color", "'#ffe08a'"),
                    p("harm", "ray_harm", "4"),
                    p("lifts", "ray_lifting", "true"),
                    p("wander", "ray_wander", "8"),
                    p("pace", "ray_pace", "5"),
                    p("seeks", "ray_seeking", "true"),
                    p("seconds", "power_seconds", "4"),
                    p("lasts", "power_lasts", "30"),
                    p("hit", "ray_hit", "[{'type':'message','text':'@text'}]"),
                    THEN,
                    p("off", "power_off", "true")),
            "action:dome",
            List.of(
                    p("name", "power_name", "'my_dome'"),
                    p("at", "power_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("radius", "power_radius", "16"),
                    p("color", "power_color", "'#ffe08a'"),
                    p("strength", "dome_strength", "100"),
                    p("heals", "dome_heals", "5"),
                    p("players", "dome_players", "true"),
                    p("monsters", "dome_monsters", "false"),
                    p("shots", "dome_shots", "false"),
                    p("inward", "dome_inward", "true"),
                    p("seconds", "power_seconds", "4"),
                    p("lasts", "power_lasts", "30"),
                    p("broken", "dome_broken", "[{'type':'message','text':'@text'}]"),
                    THEN,
                    p("off", "power_off", "true")));
}
