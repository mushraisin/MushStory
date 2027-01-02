package dev.mce.editor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Events that are nothing the player does but something that comes true (D178): a condition with a name of its own. */
final class WhenFacts {
    private WhenFacts() {}

    /**
     * @param name of its words, {@code mce.editor.when.if.<name>}
     * @param shown an item of the game
     * @param json the condition, or the label of one in {@link ConditionPieces}
     */
    record Fact(String name, String shown, String json) {}

    /** By what they are about, {@code mce.editor.when.<about>}. */
    static final Map<String, List<Fact>> ALL = all();

    private static Map<String, List<Fact>> all() {
        Map<String, List<Fact>> out = new LinkedHashMap<>();
        out.put(
                "moment",
                List.of(
                        new Fact("night", "clock", "{'fn':'hour','from':20,'to':5}"),
                        new Fact("dawn", "sunflower", "{'fn':'hour','from':5,'to':8}"),
                        new Fact("rain", "water_bucket", "{'fn':'weather','is':'rain'}"),
                        new Fact("thunder", "lightning_rod", "{'fn':'weather','is':'thunder'}"),
                        new Fact("snow", "snowball", "{'fn':'weather','is':'snow'}"),
                        new Fact("full_moon", "ender_pearl", "{'fn':'moon','is':'full'}"),
                        new Fact("day", "writable_book", "if_day"),
                        new Fact(
                                "night_rain",
                                "cauldron",
                                "{'all':[{'fn':'hour','from':20,'to':5},{'fn':'weather','is':'rain'}]}")));
        out.put(
                "state",
                List.of(
                        new Fact("still", "armor_stand", "if_still"),
                        new Fact("weak", "glass_bottle", "if_health"),
                        new Fact("dark", "torch", "{'fn':'spot','is':'dark'}"),
                        new Fact("underground", "pointed_dripstone", "{'fn':'spot','is':'underground'}"),
                        new Fact("deep", "turtle_helmet", "{'fn':'spot','is':'deep'}"),
                        new Fact("sneaks", "leather_boots", "{'fn':'doing','is':'sneaks'}"),
                        new Fact("holds", "stick", "if_holds"),
                        new Fact("wears", "leather_chestplate", "if_wears"),
                        new Fact("biome", "oak_sapling", "if_biome"),
                        new Fact("looks_at", "spyglass", "if_looks_at"),
                        new Fact("awake", "phantom_membrane", "if_awake"),
                        new Fact("mobs", "zombie_head", "if_mobs")));
        out.put(
                "place",
                List.of(
                        new Fact("powered", "lever", "if_powered"),
                        new Fact("open", "iron_door", "if_open_at"),
                        new Fact("lit", "campfire", "if_lit_at"),
                        new Fact("block", "gold_block", "if_block_at"),
                        new Fact("lies", "item_frame", "if_lies"),
                        new Fact("chest_has", "barrel", "if_chest_has"),
                        new Fact("all_at", "compass", "if_all_at")));
        out.put(
                "people",
                List.of(
                        new Fact("npc_near", "player_head", "if_npc_near"),
                        new Fact("npc_at", "oak_door", "if_npc_at"),
                        new Fact("npc_does", "leather_boots", "if_npc_does"),
                        new Fact("npc_holds", "lantern", "if_npc_holds"),
                        new Fact("dead", "skeleton_skull", "if_dead"),
                        new Fact("bond", "poppy", "if_bond"),
                        new Fact("standing", "white_banner", "if_standing"),
                        new Fact("standing_less", "black_banner", "if_standing_less"),
                        new Fact("folk_news", "goat_horn", "if_folk_news"),
                        new Fact("heard", "bell", "if_heard"),
                        new Fact("chose", "oak_sign", "if_chose"),
                        new Fact(
                                "away",
                                "cobweb",
                                "{'all':[{'op':'>=','args':[{'fn':'talked','npc':'@npc'},1]},"
                                        + "{'op':'>=','args':[{'fn':'away','npc':'@npc'},3]}]}")));
        out.put(
                "story",
                List.of(
                        new Fact("done", "written_book", "if_done"),
                        new Fact("goal", "target", "if_objective"),
                        new Fact("since", "clock", "if_since"),
                        new Fact("advancement", "golden_apple", "if_advancement"),
                        new Fact("score", "experience_bottle", "if_score"),
                        new Fact("flag", "redstone_torch", "if_flag")));
        return out;
    }

    /** The condition of a fact, or one by its label. */
    static Piece piece(String name) {
        String json = ALL.values().stream()
                .flatMap(List::stream)
                .filter(f -> f.name().equals(name))
                .map(Fact::json)
                .findFirst()
                .orElse(name);
        return json.startsWith("{") ? Piece.p("require", json) : ConditionPieces.named(json);
    }
}
