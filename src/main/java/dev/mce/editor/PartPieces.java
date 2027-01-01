package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Optional fields of the parts of characters, quests and dialogues (D53); same notation as {@link Pieces}. */
final class PartPieces {
    private PartPieces() {}

    private static List<Piece> goal(Piece... own) {
        List<Piece> out = new ArrayList<>(List.of(own));
        out.addAll(List.of(p("optional", "true"), p("hidden", "true"), p("marker", "{'target':'anchor:@anchor'}")));
        return out;
    }

    private static List<Piece> with(Piece more, List<Piece> all) {
        List<Piece> out = new ArrayList<>(List.of(more));
        out.addAll(all);
        return out;
    }

    static final Map<String, List<Piece>> LISTS = Map.of(
            "chapters",
            List.of(p("chapter", "{'id':'@id','title':'@text','entry':{'scene':'@scene'}}")),
            "values",
            List.of(p("value", "'@id'")),
            "objectives",
            List.of(
                    p("talk", "{'id':'@id','kind':'talk','text':'@text','npc':'@npc'}"),
                    p("collect", "{'id':'@id','kind':'collect','text':'@text','item':'#minecraft:logs','count':4}"),
                    p("give", "{'id':'@id','kind':'give','text':'@text','npc':'@npc','item':'#minecraft:logs','count':4}"),
                    p("kill", "{'id':'@id','kind':'kill','text':'@text','entity':'minecraft:zombie','count':3}"),
                    p("reach", "{'id':'@id','kind':'reach','text':'@text','pos':[0,0,0],'anchor':'@anchor'}"),
                    p("flag", "{'id':'@id','kind':'flag','text':'@text','when':{'fn':'flag','id':'@variable'}}"),
                    p("think", "{'id':'@id','kind':'think','text':'@text'}"),
                    p("custom", "{'id':'@id','kind':'custom','text':'@text','event':'@newid'}")),
            "rewards",
            List.of(
                    p("item", "{'item':'mce:fragment','count':1}"),
                    p("xp", "{'xp':50}"),
                    p("set", "{'set':'@variable','value':true}")),
            "endings",
            List.of(p("ending", "{'id':'@id','title':'@text'}")),
            "swaps",
            List.of(p("swap", "{'missing':'create:wrench','use':'minecraft:stick'}")),
            "fine",
            List.of(
                    p("wounds", "{'type':'wounds','hits':true,'falls':true,'burns':true}"),
                    p("hunger", "{'type':'hunger','days':3,'heal':20}"),
                    p("bag", "{'type':'bag','width':5,'height':3}"),
                    p("focus", "{'type':'focus','seconds':8,'refill':16}"),
                    p("map", "{'type':'map'}"),
                    p("growth", "{'type':'growth'}"),
                    p("purse", "{'type':'purse','every':12,'least':3,'most':7,'loses':25}"),
                    p("belt", "{'type':'belt'}"),
                    p("outdoors", "{'type':'outdoors','clouds':0.42,'shadows':0,'glare':0.6,'lamps':0.5,'water':0,'tone':'film','contrast':0,'colour':0,'warm':0,'bright':0}")));

    /** What the rules of a story for the player can be. */
    static String rule(String kind, String key) {
        String all = switch (key) {
            case "wounds" -> "off light usual hard";
            case "bag" -> "game small usual big";
            case "hunger" -> "game never slow usual hard";
            case "focus" -> "off short usual long";
            case "map" -> "off mist table paper night";
            case "sky" -> "off sky usual strong";
            case "belt" -> "glass rail game none";
            case "fragments" -> "off story rare usual often";
            case "trade" -> "fragments emeralds off";
            case "stall" -> "wagon hold jars";
            case "pause" -> "story world off";
            case "tasks" -> "short always never";
            default -> "off story long usual short";
        };
        return kind.equals("project") || key.matches("wounds|bag|hunger") ? all : "";
    }

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry(
                    "doc:project",
                    Piece.join(WorldPieces.ALL, List.of(
                            p("start", "{'scene':'@scene'}"),
                            p("autoStart", "true"),
                            p("titles", "{'look':{'as':'wall'},'previously':60}"),
                            p("chapters", "[]"),
                            p("endings", "[]"),
                            p("author", "''"),
                            p("wounds", "story_wounds", "'hard'"),
                            p("bag", "story_bag", "'small'"),
                            p("hunger", "story_hunger", "'hard'"),
                            p("focus", "story_focus", "'long'"),
                            p("map", "story_map", "'paper'"),
                            p("growth", "story_growth", "'long'"),
                            p("fragments", "story_fragments", "'often'"),
                            p("trade", "story_trade", "'emeralds'"),
                            p("stall", "story_stall", "'jars'"),
                            p("sky", "story_sky", "'off'"),
                            p("belt", "story_belt", "'game'"),
                            p("swaps", "story_swaps", "[]"),
                            p("fine", "story_fine", "[]"),
                            p("moves", "story_moves", "{'walk':'mce:walk_calm'}"),
                            p("face", "story_face", "{'eyes':true,'brows':true,'mouth':true}"),
                            p("pause", "story_pause", "'world'"),
                            p("tasks", "story_tasks", "'always'"),
                            p("style", "'oak'")))),
            Map.entry(
                    "chapter",
                    with(p("music", "chapter_music", "'minecraft:music_disc.cat'"), ConditionPieces.of("unlock"))),
            Map.entry("ending", List.of(p("text", "'@text'"))),
            Map.entry("model", List.of(p("skin", "'" + EditorKnown.SKINS + "slim/alex.png'"), p("slim", "true"), p("bust", "'medium'"), p("height", "1.6"))),
            Map.entry(
                    "model:geckolib",
                    List.of(
                            p("scale", "1.5"),
                            p("glass", "true"),
                            p("texture", "'mystory:mce/models/model.png'"),
                            p("animations", "'mystory:mce/models/model.animation.json'"))),
            Map.entry(
                    "moves",
                    List.of(
                            p("on", "moves_on", "false"),
                            p("idle", "moves_idle", "'mce:idle_hips'"),
                            p("walk", "moves_walk", "'mce:walk_calm'"),
                            p("run", "moves_run", "'mce:sprint'"),
                            p("sneak", "moves_sneak", "'mce:walk_tiptoe'"),
                            p("air", "moves_air", "'mce:air'"),
                            p("climb", "moves_climb", "'mce:climb'"),
                            p("water", "moves_water", "'mce:tread_water'"),
                            p("lively", "false"))),
            Map.entry("mien", List.of(p("eyes", "mien_eyes", "false"), p("brows", "mien_brows", "false"), p("mouth", "mien_mouth", "false"))),
            Map.entry("chance", List.of(p("chance", "2"), p("do", "[]"))),
            Map.entry("flies", List.of(p("height", "1.2"), p("sway", "0.25"))),
            Map.entry(
                    "light",
                    List.of(
                            p("color", "'#7ec8ff'"),
                            p("power", "1.0"),
                            p("range", "8.0"),
                            p("cone", "50.0"),
                            p("edge", "0.35"),
                            p("haze", "1.0"),
                            p("flicker", "0.3"),
                            p("shadow", "false"))),
            Map.entry("patrol", List.of(p("loop", "false"), p("speed", "0.6"), p("wait", "40"))),
            Map.entry("interaction", with(p("range", "3.0"), ConditionPieces.of("require"))),
            Map.entry(
                    "settings",
                    List.of(
                            p("typewriterCps", "40"),
                            p("letters", "talk_letters", "'none'"),
                            p("autoAdvance", "true"),
                            p("skippable", "false"),
                            p("film", "true"),
                            p("presentation", "'hud'"),
                            p("hands", "talk_hands", "'quiet'"),
                            p("meanwhile", "talk_meanwhile", "'stay'"),
                            p("away", "talk_away", "'go_on'"),
                            p("far", "talk_far", "14"),
                            p("calls", "talk_calls", "['@text']"))),
            Map.entry("marker", List.of(p("icon", "'minecraft:compass'"))),
            Map.entry("lookAt", List.of(p("range", "6.0"), p("headOnly", "false"))),
            Map.entry("objective:talk", goal(p("dialogue", "'@dialogue'"))),
            Map.entry("objective:collect", goal(p("count", "4"), p("consume", "true"))),
            Map.entry("objective:give", goal(p("count", "4"))),
            Map.entry("objective:kill", goal(p("count", "3"))),
            Map.entry("objective:reach", goal(p("radius", "3.0"), p("anchor", "'@anchor'"))),
            Map.entry("objective:flag", goal()),
            Map.entry("objective:think", Piece.join(List.of(p("answer", "think_answer", "'@text'")), Piece.join(Pieces.condition("when"), Pieces.condition("until")))),
            Map.entry("objective:custom", goal()),
            Map.entry("reward:item", List.of(p("count", "1"))));
}
