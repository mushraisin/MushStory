package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Optional fields of characters; same notation as {@link Pieces}. */
final class NpcPieces {
    private NpcPieces() {}

    static final Piece HOUR = p("hour", "{'at':12,'pos':[0,0,0],'anchor':'@anchor'}");

    /** Several talks of one character (D179): the first one that can begin now. */
    static final List<Piece> TALKS = List.of(
            p("talk_new", "{'dialogue':'@dialogue','often':'once','mark':true}"),
            p("talk_close", "{'dialogue':'@dialogue','require':{'op':'>=','args':[{'fn':'bond','npc':'@npc'},50]}}"),
            p("talk_night", "{'dialogue':'@dialogue','require':{'fn':'hour','from':20,'to':5}}"),
            p("talk_event", "{'dialogue':'@dialogue','require':{'fn':'happened','event':'@trigger'}}"),
            p("talk_usual", "{'dialogue':'@dialogue'}"));

    private static Piece look(String name, String when) {
        return p(
                name,
                "{'require':" + when + ",'model':{'kind':'player','skin':'" + EditorKnown.SKINS + "slim/alex.png'}}");
    }

    static final List<Piece> LOOKS = List.of(
            look("look_rain", "{'any':[{'fn':'weather','is':'rain'},{'fn':'weather','is':'thunder'}]}"),
            look("look_snow", "{'fn':'weather','is':'snow'}"),
            look("look_night", "{'fn':'hour','from':20,'to':5}"),
            look("look_event", "{'fn':'happened','event':'@trigger'}"),
            look("look_flag", "{'fn':'flag','id':'@variable'}"));

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry(
                    "doc:npc",
                    Piece.join(
                            List.of(
                                    p("dialogue", "'@dialogue'"),
                                    p("talks", "[]"),
                                    p("looks", "[]"),
                                    p("gender", "'female'"),
                                    p("unknownName", "'@text'"),
                                    p("nameColor", "'#7ec8ff'"),
                                    p("nameplate", "'near'"),
                                    p("bubbles", "false"),
                                    p("lookAt", "{'range':6.0}"),
                                    p("idle", "'mce:cross_arms'"),
                                    p("walk", "npc_walk", "'mce:walk_proud'"),
                                    p("run", "npc_run", "'mce:run_afraid'"),
                                    p("speed", "1.0"),
                                    p("doors", "'all'"),
                                    p("lively", "false"),
                                    p("mood", "npc_mood", "'sad'"),
                                    p("interaction", "{'prompt':'@text','range':3.0}"),
                                    p("bond", "npc_bond", "{'start':10}"),
                                    p("reacts", "[{'to':'weapon','says':['@text','@text']}]"),
                                    p("barks", "[{'text':'@text'}]"),
                                    p("persistent", "false"),
                                    p("portraits", "{'neutral':'@skin'}"),
                                    p("patrol", "{'points':[[0,0,0],[4,0,0]],'speed':0.6,'wait':40}"),
                                    p(
                                            "day",
                                            "[{'at':7,'pos':[0,0,0],'anchor':'@anchor'},{'at':21,'pos':[3,0,0],'anchor':'@anchor','anim':'mce:sit'}]"),
                                    p("routine", "{'steps':[]}"),
                                    p("mainhand", "'minecraft:lantern'"),
                                    p("offhand", "'minecraft:shield'"),
                                    p("wears", "['minecraft:iron_helmet']"),
                                    p("flies", "{'height':1.2}"),
                                    p("light", "{'color':'#7ec8ff'}"),
                                    p("aura", "'mce:stardust'"),
                                    p("sign", "'moth'"),
                                    p("senses", "{'sight':14,'angle':110,'hearing':7,'spot':{'text':'@text'}}"),
                                    p("invulnerable", "true")),
                            ConditionPieces.of("seenIf"))),
            Map.entry(
                    "routine", List.of(p("anchor", "'@anchor'"), p("speed", "0.6"), p("begins", "7"), p("ends", "20"))),
            Map.entry(
                    "senses",
                    Piece.join(
                            List.of(
                                    p("sight", "14"),
                                    p("angle", "110"),
                                    p("hearing", "7"),
                                    p("notice", "30"),
                                    p("forget", "120"),
                                    p("chase", "1.1"),
                                    p("marks", "false"),
                                    p("suspect", "{'text':'@text'}"),
                                    p("spot", "{'text':'@text'}"),
                                    p("lose", "{'text':'@text'}"),
                                    p("caught", "{'text':'@text'}")),
                            ConditionPieces.of("require"))),
            Map.entry("reaction", List.of(p("text", "'@text'"), p("do", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "bark",
                    Piece.join(
                            List.of(
                                    p("cooldown", "600"),
                                    p("range", "8.0"),
                                    p("voice", "'minecraft:entity.villager.ambient'")),
                            ConditionPieces.of("require"))),
            Map.entry(
                    "guest", // here as conditions cannot be asked for while the actions are made
                    Piece.join(
                            List.of(p("talk", "'@dialogue'"), p("doing", "'mce:sit'")), ConditionPieces.of("require"))),
            Map.entry(
                    "npc_talk",
                    Piece.join(List.of(p("often", "'once'"), p("mark", "true")), ConditionPieces.of("require"))),
            Map.entry("npc_look", List.of(p("name", "'@text'"))),
            Map.entry("place", Piece.join(MapPieces.PLACE_FIELDS, ConditionPieces.of("require"))),
            Map.entry("contact", Piece.join(FarPieces.CONTACT, ConditionPieces.of("require"))),
            Map.entry(
                    "hour",
                    List.of(
                            p("pos", "[0,0,0]"),
                            p("anchor", "'@anchor'"),
                            p("turn", "0"),
                            p("anim", "'mce:sit'"),
                            p("dialogue", "'@dialogue'"),
                            p("speed", "0.6"),
                            ErrandPieces.HOW)));
}
