package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Ready conditions (D20, D53, D178); same notation as {@link Pieces}. {@link AddGroups} says which belong together. */
final class ConditionPieces {
    private ConditionPieces() {}

    private static final List<Piece> ALL = List.of(
            // the time and the weather
            p("if_hour", "{'fn':'hour','from':20,'to':6}"),
            p("if_weather", "{'fn':'weather','is':'rain'}"),
            p("if_moon", "{'fn':'moon','is':'full'}"),
            p("if_day", "{'op':'>=','args':[{'fn':'day'},3]}"),
            p("if_looped", "{'fn':'looped','times':1}"),
            // the player
            p("if_doing", "{'fn':'doing','is':'sneaks'}"),
            p("if_still", "{'op':'>=','args':[{'fn':'still'},20]}"),
            p("if_health", "{'op':'<','args':[{'fn':'health'},30]}"),
            p("if_hunger", "{'op':'<','args':[{'fn':'hunger'},30]}"),
            p("if_wounds", "{'op':'>=','args':[{'fn':'wounds'},1]}"),
            p("if_awake", "{'op':'>=','args':[{'fn':'awake'},24]}"),
            p("if_growth", "{'op':'>=','args':[{'fn':'growth','id':'legs'},1]}"),
            p("if_xp", "{'op':'>=','args':[{'fn':'xp'},10]}"),
            p("if_armor", "{'op':'>=','args':[{'fn':'armor'},10]}"),
            p("if_deaths", "{'op':'>=','args':[{'fn':'deaths'},1]}"),
            p("if_plays", "{'fn':'plays','hero':'@npc'}"),
            p("if_players", "{'op':'>=','args':[{'fn':'player_count'},2]}"),
            p("if_luck", "{'op':'<=','args':[{'fn':'luck'},30]}"),
            // things
            p("if_item", "{'fn':'has_item','item':'minecraft:bread','count':1}"),
            p("if_holds", "{'fn':'holds','item':'minecraft:torch'}"),
            p("if_wears", "{'fn':'wears','item':'minecraft:leather_helmet'}"),
            p("if_purse", "{'op':'>=','args':[{'fn':'purse'},5]}"),
            p("if_lies", "{'fn':'lies','anchor':'@anchor','pos':[0,0,0],'item':'minecraft:bread','count':1,'range':2}"),
            p(
                    "if_chest_has",
                    "{'fn':'chest_has','anchor':'@anchor','pos':[0,0,0],'item':'minecraft:bread','count':1}"),
            // where the player is, and what is at a place
            p("if_near", "{'fn':'player_at','anchor':'@anchor','pos':[0,0,0],'range':4}"),
            p("if_spot", "{'fn':'spot','is':'dark'}"),
            p("if_biome", "{'fn':'biome','is':'#minecraft:is_forest'}"),
            p("if_dimension", "{'fn':'dimension','is':'minecraft:the_nether'}"),
            p("if_mod", "{'fn':'mod','is':'minecraft'}"),
            p("if_advancement", "{'fn':'advancement','is':'minecraft:story/mine_diamond'}"),
            p("if_score", "{'op':'>=','args':[{'fn':'score','board':'points'},10]}"),
            p("if_stands_on", "{'fn':'stands_on','block':'minecraft:sand'}"),
            p("if_looks_at", "{'fn':'looks_at','block':'minecraft:bookshelf'}"),
            p("if_light", "{'op':'<=','args':[{'fn':'light'},4]}"),
            p("if_height", "{'op':'<','args':[{'fn':'height'},0]}"),
            p("if_powered", "{'fn':'powered','anchor':'@anchor','pos':[0,0,0]}"),
            p("if_open_at", "{'fn':'open_at','anchor':'@anchor','pos':[0,0,0]}"),
            p("if_lit_at", "{'fn':'lit_at','anchor':'@anchor','pos':[0,0,0]}"),
            p("if_block_at", "{'fn':'block_at','anchor':'@anchor','pos':[0,0,0],'block':'minecraft:gold_block'}"),
            p("if_all_at", "{'fn':'all_at','anchor':'@anchor','pos':[0,0,0],'range':6}"),
            // people
            p("if_bond", "{'op':'>=','args':[{'fn':'bond','npc':'@npc'},50]}"),
            p("if_bond_less", "{'op':'<','args':[{'fn':'bond','npc':'@npc'},25]}"),
            p("if_standing", "{'op':'>=','args':[{'fn':'standing','folk':'@folk'},65]}"),
            p("if_standing_less", "{'op':'<','args':[{'fn':'standing','folk':'@folk'},20]}"),
            p("if_folk_news", "{'fn':'folk_news','folk':'@folk'}"),
            p("if_knows", "{'fn':'knows','npc':'@npc'}"),
            p("if_talked", "{'op':'>=','args':[{'fn':'talked','npc':'@npc'},1]}"),
            p("if_away", "{'op':'>=','args':[{'fn':'away','npc':'@npc'},3]}"),
            p("if_heard", "{'fn':'heard','dialogue':'@dialogue'}"),
            p("if_chose", "{'fn':'chose','answer':'@answer'}"),
            p("if_npc_near", "{'op':'<','args':[{'fn':'far_from','npc':'@npc'},4]}"),
            p("if_npc_at", "{'fn':'npc_at','anchor':'@anchor','pos':[0,0,0],'npc':'@npc','range':3}"),
            p("if_npc_does", "{'fn':'npc_does','npc':'@npc','is':'stands'}"),
            p("if_npc_holds", "{'fn':'npc_holds','npc':'@npc','item':'minecraft:lantern'}"),
            p("if_seen", "{'fn':'seen'}"),
            p("if_together", "{'fn':'together','npc':'@npc'}"),
            p("if_dead", "{'fn':'dead','npc':'@npc'}"),
            // the story
            p("if_done", "{'op':'==','args':[{'fn':'quest_state','id':'@quest'},'completed']}"),
            p("if_quest", "{'op':'==','args':[{'fn':'quest_state','id':'@quest'},'active']}"),
            p("if_objective", "{'fn':'objective_done','quest':'@quest','objective':'goal'}"),
            p("if_reached", "{'fn':'reached','id':'@reached'}"),
            p("if_happened", "{'fn':'happened','event':'@trigger'}"),
            p("if_since", "{'op':'>=','args':[{'fn':'since','event':'@trigger'},10]}"),
            p("if_note", "{'fn':'has_note','note':'@note'}"),
            p("if_realm", "{'fn':'realm_open','realm':'@realm'}"),
            p("if_realm_seen", "{'fn':'realm_seen','realm':'@realm'}"),
            p("if_role", "{'fn':'role_open','role':'@role'}"),
            p("if_role_points", "{'op':'>=','args':[{'fn':'role_points','role':'@role'},1]}"),
            p("if_role_step", "{'op':'>=','args':[{'fn':'role_step','role':'@role','step':'strong'},1]}"),
            p("if_clue", "{'fn':'has_clue','clue':'knife'}"),
            p("if_flag", "{'fn':'flag','id':'@variable'}"),
            p("if_value", "{'var':'@variable','op':'>=','value':1}"),
            // fear
            p("if_fear", "{'op':'>=','args':[{'fn':'fear'},50]}"),
            p("if_mobs", "{'op':'>=','args':[{'fn':'mobs'},1]}"),
            p("if_lit", "{'op':'>=','args':[{'fn':'lit'},1]}"),
            p("if_lens", "{'op':'>=','args':[{'fn':'lens'},1]}"),
            p("if_hidden", "{'op':'>=','args':[{'fn':'hidden'},1]}"),
            p("if_hunted", "{'op':'>=','args':[{'fn':'hunted'},1]}"),
            p("if_hunter_sees", "{'op':'>=','args':[{'fn':'hunted'},2]}"));

    /** The conditions a field may hold. */
    static List<Piece> of(String field) {
        return ALL.stream().map(x -> new Piece(field, x.label(), x.json())).toList();
    }

    /** One of them by its label. */
    static Piece named(String label) {
        return ALL.stream().filter(p -> p.label().equals(label)).findFirst().orElseThrow();
    }

    static boolean is(Piece p) {
        return p.label().startsWith("if_");
    }

    private static final List<Piece> PLACE = List.of(p("anchor", "'@anchor'"), p("pos", "[0,0,0]")),
            AROUND = Piece.join(PLACE, List.of(p("range", "3")));

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry("fn:has_item", List.of(p("count", "1"), p("tag", "true"))),
            Map.entry("fn:growth", List.of(p("kind", "'courage'"))),
            Map.entry("fn:seen", List.of(p("npc", "'@npc'"))),
            Map.entry("fn:together", List.of(p("npc", "'@npc'"), p("how", "'hand'"))),
            Map.entry("fn:player_count", List.of(p("range", "16.0"))),
            Map.entry("fn:block_at", PLACE),
            Map.entry("fn:powered", PLACE),
            Map.entry("fn:open_at", PLACE),
            Map.entry("fn:lit_at", PLACE),
            Map.entry("fn:chest_has", Piece.join(PLACE, List.of(p("count", "1")))),
            Map.entry("fn:lies", Piece.join(AROUND, List.of(p("count", "1")))),
            Map.entry("fn:npc_at", AROUND),
            Map.entry("fn:player_at", AROUND),
            Map.entry("fn:all_at", AROUND));
}
