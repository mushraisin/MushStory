package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** The land moves (D280); same notation as {@link Pieces}. */
final class TerrainPieces {
    private TerrainPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("land_wave", "{'type':'land_wave','anchor':'@anchor'}"),
            p("rift", "{'type':'rift','anchor':'@anchor','name':'my_rift','points':[[3,0,-8],[5,0,0],[3,0,8]]}"),
            p("rift_close", "{'type':'rift','name':'my_rift','close':true}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:land_wave",
            List.of(
                    p("at", "wave_at", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("radius", "wave_radius", "40"),
                    p("speed", "wave_speed", "8"),
                    p("height", "wave_height", "2"),
                    p("times", "wave_times", "3"),
                    p("gap", "wave_gap", "3"),
                    p("inward", "wave_inward", "true"),
                    p("block", "wave_block", "'minecraft:grass_block'"),
                    p("plants", "wave_plants", "['minecraft:poppy','minecraft:short_grass']"),
                    p("thick", "wave_thick", "0.5"),
                    p("throws", "wave_throws", "false"),
                    p("harm", "wave_harm", "4"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "action:rift",
            List.of(
                    p("name", "rift_name", "'my_rift'"),
                    p("anchor", "'@anchor'"),
                    p("points", "rift_points", "[[3,0,-8],[5,0,0],[3,0,8]]"),
                    p("width", "rift_width", "6"),
                    p("depth", "rift_depth", "20"),
                    p("seconds", "rift_seconds", "8"),
                    p("inside", "rift_inside", "'minecraft:lava'"),
                    p("fill", "rift_fill", "4"),
                    p("open", "rift_open", "20"),
                    p("close", "rift_closes", "true"),
                    p("fell", "rift_fell", "[{'type':'message','text':'@text'}]"),
                    p("then", "[{'type':'message','text':'@text'}]")));
}
