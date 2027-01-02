package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Actions that change the world around the player or how they see it; same notation as {@link Pieces}. */
final class RealmPieces {
    private RealmPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("focus", "{'type':'focus','seconds':8,'refill':16}"),
            p("focus_off", "{'type':'focus','on':false}"),
            p("time", "{'type':'time','to':21,'seconds':4}"),
            p("time_stay", "{'type':'time','to':21,'seconds':4,'stay':true}"),
            p(
                    "loop",
                    "{'type':'loop','from':7,'to':22,'anchor':'@anchor','pos':[0,0,0],'again':[{'type':'message','text':'@say_again'}]}"),
            p("loop_off", "{'type':'loop','on':false}"),
            p("build", "{'type':'build','build':'@build','how':'rise','seconds':4}"),
            p("build_goes", "{'type':'build','build':'@build','gone':true,'how':'rise','seconds':4}"),
            p("build_unseen", "{'type':'build','build':'@build','how':'unseen'}"),
            p("twin", "{'type':'twin','anchor':'@anchor','other':'@anchor','radius':32,'look':'sepia'}"),
            p("twin_swap", "{'type':'twin','swap':true}"),
            p("twin_off", "{'type':'twin','on':false}"),
            p("disaster", "{'type':'disaster','kind':'storm','power':0.7,'seconds':60}"),
            p("blizzard", "{'type':'disaster','kind':'blizzard','power':0.7,'seconds':90,'covers':4}"),
            p("sandstorm", "{'type':'disaster','kind':'sand','power':0.7,'seconds':90,'covers':4}"),
            p("quake", "{'type':'disaster','kind':'quake','power':0.7,'seconds':8}"),
            p("disaster_off", "{'type':'disaster','on':false}"),
            p("heroes", "{'type':'heroes','cast':[{'hero':'me'},{'hero':'@npc'}]}"),
            p("hero_as", "{'type':'heroes','as':'@npc'}"),
            p("hero_offer", "{'type':'heroes','offer':[],'must':true}"),
            p("hero_free", "{'type':'heroes','offer':[],'open':'always'}"),
            p("hero_shut", "{'type':'heroes','open':'never'}"),
            p("heroes_off", "{'type':'heroes','on':false}"),
            p("style", "{'type':'style','style':'oak'}"),
            p("style_off", "{'type':'style','on':false}"));

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry(
                    "action:focus",
                    List.of(
                            p("on", "false"),
                            p("seconds", "8"),
                            p("refill", "16"),
                            p("beings", "false"),
                            p("slow", "false"),
                            p("look", "'cold'"))),
            Map.entry(
                    "action:build",
                    List.of(
                            p("anchor", "'@anchor'"),
                            p("pos", "[0,0,0]"),
                            p("seconds", "4"),
                            p("how", "'rise'"),
                            p("air", "false"),
                            p("gone", "build_gone", "true"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:twin",
                    List.of(
                            p("on", "false"),
                            p("name", "'twin'"),
                            p("anchor", "'@anchor'"),
                            p("other", "'@anchor'"),
                            p("radius", "32"),
                            p("key", "false"),
                            p("look", "'sepia'"),
                            p("swap", "true"))),
            Map.entry(
                    "action:disaster",
                    List.of(
                            p("on", "false"),
                            p("kind", "'storm'"),
                            p("power", "0.7"),
                            p("seconds", "60"),
                            p("harm", "true"),
                            p("covers", "4"),
                            p("stays", "true"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:heroes",
                    List.of(
                            p("on", "false"),
                            p("cast", "[{'hero':'me'},{'hero':'@npc'}]"),
                            p("as", "'@npc'"),
                            p("offer", "[]"),
                            p("open", "'always'"),
                            p("must", "true"),
                            p("seconds", "20"),
                            p("fly", "false"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "hero",
                    List.of(
                            p("about", "'@text'"),
                            p("doing", "'mce:sit'"),
                            p("near", "'mce:wave'"),
                            p("taken", "'mce:nod'"),
                            p("anchor", "'@anchor'"),
                            p("pos", "[0,0,0]"),
                            p("items", "[{'item':'minecraft:iron_sword'}]"),
                            p("health", "30"),
                            p("speed", "1.2"),
                            p("power", "1.5"),
                            p("can", "[{'type':'focus','seconds':8,'refill':16}]"))),
            Map.entry("thing", List.of(p("count", "5"))),
            Map.entry("action:style", List.of(p("on", "false"), p("style", "'oak'"))),
            Map.entry(
                    "action:time",
                    List.of(p("seconds", "4"), p("stay", "true"), p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:loop",
                    List.of(
                            p("on", "false"),
                            p("name", "'loop'"),
                            p("from", "7"),
                            p("to", "22"),
                            p("pos", "[0,0,0]"),
                            p("anchor", "'@anchor'"),
                            p("death", "false"),
                            p("items", "false"),
                            p("world", "false"),
                            p("forget", "['@variable']"),
                            p("again", "[{'type':'message','text':'@text'}]"))));
}
