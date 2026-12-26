package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** A fight with somebody strong (D79, D160) and a duel (D83, D161); same notation as {@link Pieces}. */
final class FightPieces {
    private FightPieces() {}

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry(
                    "action:duel",
                    List.of(
                            p("time", "26"),
                            p("item", "'minecraft:iron_sword'"),
                            p("look", "duel_look", "'plain'"),
                            p("won", "[{'type':'message','text':'@text'}]"),
                            p("lost", "fight_lost", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:boss",
                    List.of(
                            p("name", "boss_name", "'@say_boss'"),
                            p("look", "boss_look", "'horns'"),
                            p("health", "60"),
                            p("damage", "5"),
                            p("speed", "1.2"),
                            p("room", "18.0"),
                            p("item", "'minecraft:iron_axe'"),
                            p("won", "[{'type':'message','text':'@text'}]"),
                            p("lost", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "phase",
                    List.of(
                            p("below", "50"),
                            p("title", "phase_title", "'@text'"),
                            p("pause", "phase_pause", "20"),
                            p("do", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "blow",
                    List.of(
                            p("power", "blow_power", "1.5"),
                            p("ready", "30"),
                            p("count", "3"),
                            p("entity", "blow_entity", "'minecraft:zombie'"),
                            p("anim", "blow_anim", "'mce:swing'"),
                            p("effect", "blow_effect", "'mce:fire'"))));
}
