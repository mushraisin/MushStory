package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Actions about what goes on inside the player (D94); same notation as {@link Pieces}. */
final class InnerPieces {
    private InnerPieces() {}

    static final List<Piece> CURES = List.of(
            p("cure", "{'item':'minecraft:paper','way':'wind'}"),
            p("cure_drink", "{'item':'minecraft:milk_bucket','way':'drink','power':0,'numb':true}"));

    static final List<Piece> ACTIONS = List.of(
            p(
                    "fear",
                    "{'type':'fear','rise':60,'calm':25,'visions':[{'kind':'whisper','from':35,'every':14,'text':'@say_whisper'},"
                            + "{'kind':'eyes','from':45,'every':11},{'kind':'steps','from':55,'every':20},"
                            + "{'kind':'knock','from':65,'every':40},{'kind':'figure','from':75,'every':30}]}"),
            p("fear_add", "{'type':'fear','add':40}"),
            p("fear_off", "{'type':'fear','on':false}"),
            p("wounds", "{'type':'wounds','hits':true,'falls':true,'burns':true}"),
            p("medicine", "{'type':'give','item':'mce:bandage','count':3}"),
            p("wound", "{'type':'wounds','hurt':'leg_right','kind':'cut','power':2}"),
            p("wounds_heal", "{'type':'wounds','heal':'all'}"),
            p("wounds_off", "{'type':'wounds','on':false}"),
            p("hunger", "{'type':'hunger','days':3,'heal':20}"),
            p("hunger_add", "{'type':'hunger','add':-50}"),
            p("hunger_off", "{'type':'hunger','on':false}"),
            p("bag", "{'type':'bag','width':5,'height':3}"),
            p("bag_give", "{'type':'give','item':'mce:backpack'}"),
            p("belt_give", "{'type':'give','item':'mce:leather_belt'}"),
            p("bag_off", "{'type':'bag','on':false}"),
            p("belt", "{'type':'belt','look':'glass'}"),
            p("belt_quiet", "{'type':'belt','quiet':true}"),
            p("belt_none", "{'type':'belt','look':'none'}"),
            p("outdoors", "{'type':'outdoors','clouds':0.7,'shadows':0}"),
            p("outdoors_off", "{'type':'outdoors','on':false}"),
            p(
                    "dream",
                    "{'type':'dream','kind':'dream','anchor':'@anchor','seconds':0,'then':[{'type':'message','text':'@text'}]}"),
            p("dream_memory", "{'type':'dream','kind':'memory','anchor':'@anchor','seconds':30}"),
            p("dream_nightmare", "{'type':'dream','kind':'nightmare','anchor':'@anchor','seconds':0}"),
            p("dream_off", "{'type':'dream','on':false}"),
            p("lights", "{'type':'lights','how':'flicker','radius':16,'seconds':2}"),
            p("lights_towards", "{'type':'lights','how':'towards','radius':24,'seconds':6}"),
            p("lights_on", "{'type':'lights','on':false}"),
            p("scare", "{'type':'scare','power':0.8}"));

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry(
                    "action:fear",
                    List.of(
                            p("on", "false"),
                            p("add", "40"),
                            p("rise", "60"),
                            p("calm", "25"),
                            p("npc", "'@npc'"),
                            p("monsters", "false"),
                            p("visions", "[{'kind':'whisper','from':35,'every':14,'text':'@say_whisper'}]"),
                            p("meter", "true"),
                            p("full", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:hunger",
                    List.of(
                            p("on", "false"),
                            p("add", "-50"),
                            p("days", "3"),
                            p("heal", "20"),
                            p("varied", "false"),
                            p("warm", "false"),
                            p("gives", "meal_gives", "false"),
                            p("harm", "false"),
                            p("hungry", "[{'type':'message','text':'@text'}]"),
                            p("empty", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:bag",
                    List.of(
                            p("on", "false"),
                            p("width", "bag_width", "5"),
                            p("height", "bag_height", "3"),
                            p("slots", "bag_slots", "4"),
                            p("belts", "[{'item':'minecraft:lead','weapons':1,'lights':1,'slots':0}]"),
                            p("lamp", "belt_lamp", "'always'"),
                            p("sizes", "[{'item':'minecraft:book','width':1,'height':2}]"),
                            p("packs", "[{'item':'minecraft:bundle','width':5,'height':3}]"))),
            Map.entry(
                    "girdle",
                    List.of(
                            p("weapons", "belt_weapons", "1"),
                            p("lights", "belt_lights", "1"),
                            p("hidden", "belt_hidden", "1"),
                            p("slots", "belt_slots", "2"))),
            Map.entry("sized", List.of(p("width", "bag_width", "2"), p("height", "bag_height", "2"))),
            Map.entry(
                    "pack",
                    List.of(
                            p("width", "bag_width", "5"),
                            p("height", "bag_height", "3"),
                            p("look", "pack_look", "'leather'"))),
            Map.entry(
                    "action:outdoors",
                    List.of(
                            p("tone", "outdoors_tone", "'warm'"),
                            p("bright", "outdoors_bright", "0.2"),
                            p("contrast", "outdoors_contrast", "0.2"),
                            p("colour", "outdoors_colour", "0.2"),
                            p("warm", "outdoors_warm", "0.2"),
                            p("water", "outdoors_water", "0.7"),
                            p("sky", "outdoors_sky", "false"),
                            p("clouds", "outdoors_clouds", "0.7"),
                            p("shadows", "outdoors_shadows", "0.7"),
                            p("glare", "outdoors_glare", "0.3"),
                            p("lamps", "outdoors_lamps", "0.8"),
                            p("soft", "outdoors_soft", "0.8"),
                            p("on", "false"))),
            Map.entry(
                    "action:belt",
                    List.of(
                            p("look", "belt_look", "'glass'"),
                            p("health", "false"),
                            p("food", "false"),
                            p("items", "false"),
                            p("level", "false"),
                            p("quiet", "true"))),
            Map.entry(
                    "action:dream",
                    List.of(
                            p("on", "false"),
                            p("anchor", "'@anchor'"),
                            p("pos", "[0,0,0]"),
                            p("far", "30"),
                            p("seconds", "30"),
                            p("back", "false"),
                            p("gravity", "0.3"),
                            p("speed", "0.8"),
                            p("look", "'sepia'"),
                            p("floating", "false"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:lights",
                    List.of(
                            p("on", "false"),
                            p("name", "'lights'"),
                            p("how", "'random'"),
                            p("anchor", "'@anchor'"),
                            p("pos", "[0,0,0]"),
                            p("radius", "16"),
                            p("seconds", "2"),
                            p("stay", "10"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:scare",
                    List.of(
                            p("npc", "'@npc'"),
                            p("anim", "'mce:scare'"),
                            p("sound", "'minecraft:entity.ghast.scream'"),
                            p("power", "0.8"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:wounds",
                    List.of(
                            p("on", "false"),
                            p("hurt", "'leg_right'"),
                            p("power", "2"),
                            p("kind", "wound_kind", "'broken'"),
                            p("heal", "'all'"),
                            p("hits", "true"),
                            p("falls", "true"),
                            p("burns", "true"),
                            p("harms", "[{'by':'minecraft:wolf','part':'leg_left'}]"),
                            p("chance", "wound_chance", "0.5"),
                            p("mend", "300"),
                            p("cures", "[{'item':'minecraft:paper','way':'wind'}]"),
                            p("kit", "false"),
                            p("meter", "false"),
                            p("healed", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "harm",
                    List.of(
                            p("kind", "wound_kind", "'broken'"),
                            p("part", "'leg_left'"),
                            p("power", "3"),
                            p("chance", "harm_chance", "1"))),
            Map.entry(
                    "cure",
                    List.of(
                            p("way", "'wind'"),
                            p("kind", "wound_kind", "'cut'"),
                            p("part", "'head'"),
                            p("seconds", "3"),
                            p("power", "1"),
                            p("lasts", "60"),
                            p("clean", "true"),
                            p("numb", "true"),
                            p("calm", "40"),
                            p("hearts", "4"),
                            p("potion", "'minecraft:regeneration'"),
                            p("time", "60"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry("fn:wounds", List.of(p("part", "'leg_right'"))),
            Map.entry(
                    "vision",
                    List.of(
                            p("from", "40"),
                            p("every", "15"),
                            p("text", "'@text'"),
                            p("npc", "'@npc'"),
                            p("sound", "'minecraft:entity.ghast.ambient'"),
                            p("do", "[{'type':'message','text':'@text'}]"))));
}
