package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** The map of a story (D106); same notation as {@link Pieces}. */
final class MapPieces {
    private MapPieces() {}

    private static final String PLACE = "{'id':'place','name':'@text','anchor':'@anchor','known':true}";

    static final List<Piece> ACTIONS = List.of(
            p("map", "{'type':'map','places':[" + PLACE + "]}"),
            p("map_paper", "{'type':'map','look':'paper','places':[" + PLACE + "]}"),
            p("map_night", "{'type':'map','look':'night','places':[" + PLACE + "]}"),
            p("map_off", "{'type':'map','on':false}"),
            p("map_place", "{'type':'map_place','place':'camp','show':true}"));

    static final List<Piece> PLACES =
            List.of(p("place", PLACE), p("place", "place_hidden", "{'id':'place','name':'@text','anchor':'@anchor'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:map",
            List.of(
                    p("on", "false"),
                    p("map", "'cave'"),
                    p("look", "map_look", "'paper'"),
                    p("places", "[" + PLACE + "]"),
                    p("from", "map_from", "'places'"),
                    p("size", "512"),
                    p("open", "true"),
                    p("time", "false"),
                    p("show", "true")),
            "action:map_place",
            List.of(p("map", "'cave'"), p("place", "'camp'"), p("known", "false"), p("show", "true")));

    /** Of one place; asked for by {@link NpcPieces}, as conditions come later than actions. */
    static final List<Piece> PLACE_FIELDS = List.of(
            p("id", "'camp'"),
            p("name", "'@text'"),
            p("about", "'@text'"),
            p("anchor", "'@anchor'"),
            p("pos", "[0,0,0]"),
            p("icon", "'minecraft:bell'"),
            p("known", "true"),
            p("travel", "false"),
            p("near", "24"),
            p("found", "[{'type':'message','text':'@text'}]"),
            p("then", "[{'type':'message','text':'@text'}]"));
}
