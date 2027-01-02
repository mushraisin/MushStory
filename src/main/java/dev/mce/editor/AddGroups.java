package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.core.Ready;
import dev.mce.runtime.story.Steps;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What can be added, sorted by what the author wants to happen (D77). Nothing is left out: the rest is under "more". */
record AddGroups(Map<String, List<Piece>> groups) {
    /** Without the ready mechanics nothing of them is offered (D237). */
    AddGroups {
        if (!Ready.here()) {
            Map<String, List<Piece>> left = new LinkedHashMap<>();
            groups.forEach((group, all) -> {
                List<Piece> some = all.stream().filter(p -> Ready.plays(p.json())).toList();
                if (!some.isEmpty()) left.put(group, some);
            });
            groups = left;
        }
    }

    /** Before the name of an action of the story that is put into a scene. */
    static final String DO = "do_";

    private static final Map<String, String> SCENE = ordered(
            "people",
            "anim move_player actor pose_track wounded_after hold touch handshake hug do_errand do_errand_fetch do_errand_take do_errand_give do_errand_off do_chat do_chat_secret do_chat_join do_chat_walk do_chat_trade do_chat_quarrel do_chat_off do_offer do_offer_story do_ask do_ask_show do_ask_any do_ask_off do_act do_walk do_together do_apart do_reveal do_wear do_wear_off do_dress do_dress_off do_dress_player do_dress_player_off do_face_on do_face_off do_move do_move_free do_stand do_stand_more do_stand_away",
            "camera",
            "camera smooth_move eyes eyes_of look",
            "bond",
            "do_camp do_bond do_bond_less do_bond_by do_standing_up do_standing_down do_standing_set do_standing_hush",
            "far",
            "do_device do_device_phone do_device_mirror do_device_off do_call do_call_radio do_call_mirror",
            "map",
            "do_map do_map_paper do_map_night do_map_off do_map_place",
            "reel",
            "do_title_wall do_title_world do_moment do_previously do_credits do_comic do_comic_page",
            "words",
            "subtitle screen_text do_title dialogue do_message do_note",
            "sound",
            "audio do_music do_music_off",
            "screen",
            "shake flash fade filter blur slow do_panel_on do_panel_off do_filter do_filter_off do_style do_style_off",
            "things",
            "prop block particle effect effect_on do_door do_give do_shop do_examine",
            "choice",
            "control_cursor control_choose control_react control_mash control_hold do_code do_word",
            "riddle",
            "do_beams do_beams_off do_lock do_melody do_rune do_shadow do_unearth",
            "sleuth",
            "do_focus do_focus_off do_clue do_clue_off do_board do_board_off do_inquiry do_photo do_photo_off do_vision do_vision_off",
            "way",
            "do_go do_travel do_mover do_mover_go do_mover_off do_push do_push_away do_climb do_climb_off do_hook do_swing do_hook_off do_ride do_fly do_zip do_air do_air_off do_current do_wind do_current_off",
            "fight",
            "do_boss do_happening do_happening_off do_defend do_defend_off do_summon do_summon_off do_duel do_companion do_companion_stop do_skills do_chase",
            "body",
            "do_potion do_potion_off do_wounds do_wound do_medicine do_wounds_heal do_wounds_off do_hunger do_hunger_add do_hunger_off do_bag do_bag_give do_belt_give do_bag_off do_belt do_belt_quiet do_belt_none do_outdoors do_outdoors_off do_heart do_heart_stop",
            "grow",
            "do_growth do_growth_own do_moment_kind do_memory_moth do_memory_moth_near do_growth_open do_growth_off",
            "money",
            "do_money_give do_money_take do_scatter do_purse do_purse_off",
            "horror",
            "do_fear do_fear_add do_fear_off do_hunt do_hunt_off do_hide do_hide_off do_noise do_statue do_statue_blinks do_statue_off do_unseen_shut do_unseen_open do_unseen_move do_unseen_turn do_unseen_swap do_unseen do_unseen_off do_glass do_glass_guest do_glass_other do_glass_late do_glass_nobody do_glass_cracked do_glass_breaks do_glass_writes do_glass_reaches do_haunt do_haunt_once do_haunt_off do_tape do_tape_past do_tape_off do_dolls do_dolls_near do_dolls_off do_glass_room do_glass_window do_glass_off do_corridor do_corridor_mine do_corridor_endless do_corridor_off do_build_unseen do_lens_night do_lens_hidden do_lens_words do_lens_living do_lens_own do_lens_off do_handlight do_handlight_own do_handlight_off do_lights do_lights_towards do_lights_on do_scare",
            "dream",
            "do_dream do_dream_memory do_dream_nightmare do_dream_off",
            "world",
            "do_realm_open do_realm_lock do_realm_hide do_realm_go do_realms do_role_open do_role_lock do_role_hide do_role_play do_role_points do_role_learn do_role_forget do_roles sky planet time weather do_time do_time_stay do_disaster do_blizzard do_sandstorm do_quake do_disaster_off do_land_wave do_rift do_rift_close do_weightless do_weightless_self do_weightless_off do_ray do_ray_lifts do_ray_seeks do_ray_off do_dome do_dome_cage do_dome_off do_gun do_gun_cannon do_gun_ray do_gun_off do_effort do_effort_lever do_effort_off do_loose do_loose_rope do_loose_door do_loose_off do_shove do_build do_build_goes do_twin do_twin_swap do_twin_off do_loop do_loop_off do_zone_calm do_zone_whole do_zone_in do_zone_out do_zone_off",
            "story",
            "do_heroes do_hero_as do_hero_offer do_hero_free do_hero_shut do_heroes_off do_quest do_set do_scene do_chapter do_ending do_teleport do_revive do_revive_off do_skip do_skip_time do_later do_await do_signal do_timer do_timer_stop do_check do_random do_once do_once_day do_function do_command checkpoint jump_to");

    private static final Map<String, String> ACTIONS = ordered(
            "people",
            "stand stand_more stand_away errand errand_fetch errand_take errand_give errand_off chat chat_secret chat_join chat_walk chat_trade chat_quarrel chat_off offer offer_story ask ask_show ask_any ask_off walk act act_player wear wear_off dress dress_off dress_player dress_player_off face_on face_off wounded move move_free together apart reveal",
            "bond",
            "camp bond bond_less bond_by standing_up standing_down standing_set standing_hush",
            "far",
            "device device_phone device_mirror device_off call call_radio call_mirror",
            "map",
            "map map_paper map_night map_off map_place",
            "reel",
            "title_wall title_world moment previously credits comic comic_page",
            "words",
            "message screen_text title dialogue note examine code word",
            "sound",
            "sound music music_off",
            "screen",
            "scene panel_on panel_off filter filter_off effect effect_npc style style_off",
            "things",
            "give shop door block",
            "riddle",
            "beams beams_off lock melody rune shadow unearth",
            "sleuth",
            "focus focus_off clue clue_off board board_off inquiry photo photo_off vision vision_off",
            "way",
            "go travel mover mover_go mover_off push push_away climb climb_off hook swing hook_off ride fly zip air air_off current wind current_off",
            "fight",
            "happening happening_off defend defend_off summon summon_off boss duel companion companion_stop skills chase",
            "body",
            "potion potion_off wounds wound medicine wounds_heal wounds_off hunger hunger_add hunger_off bag bag_give belt_give bag_off belt belt_quiet belt_none outdoors outdoors_off heart heart_stop",
            "grow",
            "growth growth_own moment_kind memory_moth memory_moth_near growth_open growth_off",
            "money",
            "money_give money_take scatter purse purse_off",
            "horror",
            "fear fear_add fear_off hunt hunt_off hide hide_off noise statue statue_blinks statue_off unseen_shut unseen_open unseen_move unseen_turn unseen_swap unseen unseen_off glass glass_guest glass_other glass_late glass_nobody glass_cracked glass_breaks glass_writes glass_reaches haunt haunt_once haunt_off tape tape_past tape_off dolls dolls_near dolls_off glass_room glass_window glass_off corridor corridor_mine corridor_endless corridor_off build_unseen lens_night lens_hidden lens_words lens_living lens_own lens_off handlight handlight_own handlight_off lights lights_towards lights_on scare",
            "dream",
            "dream dream_memory dream_nightmare dream_off",
            "world",
            "realm_open realm_lock realm_hide realm_go realms role_open role_lock role_hide role_play role_points role_learn role_forget roles time time_stay disaster blizzard sandstorm quake disaster_off land_wave rift rift_close weightless weightless_self weightless_off ray ray_lifts ray_seeks ray_off dome dome_cage dome_off gun gun_cannon gun_ray gun_off effort effort_lever effort_off loose loose_rope loose_door loose_off shove build build_goes twin twin_swap twin_off loop loop_off zone_calm zone_whole zone_in zone_out zone_off",
            "story",
            "heroes hero_as hero_offer hero_free hero_shut heroes_off quest set chapter ending teleport revive revive_off skip skip_time",
            "when",
            "later await signal timer timer_stop random once once_day check function command");

    /** In a scene there is a simpler piece for the same. */
    private static final java.util.Set<String> TWICE = java.util.Set.of(
            "do", "set", "do_screen_text", "do_block", "do_sound", "do_effect", "do_effect_npc", "do_dialogue", "do_act_player");

    /** What a condition can be about (D178). */
    private static final Map<String, String> CONDITIONS = ordered(
            "moment",
            "if_hour if_weather if_moon if_day if_looped",
            "me",
            "if_doing if_still if_health if_hunger if_wounds if_awake if_growth if_xp if_armor if_deaths if_plays"
                    + " if_players if_luck",
            "things",
            "if_item if_holds if_wears if_purse if_lies if_chest_has",
            "place",
            "if_near if_spot if_biome if_dimension if_stands_on if_looks_at if_light if_height if_powered if_open_at"
                    + " if_lit_at if_block_at if_all_at",
            "people",
            "if_bond if_bond_less if_standing if_standing_less if_folk_news if_knows if_talked if_away if_heard if_chose if_npc_near if_npc_at if_npc_does if_npc_holds if_dead if_seen if_role if_role_points if_role_step"
                    + " if_together",
            "story",
            "if_done if_quest if_objective if_reached if_happened if_since if_note if_realm if_realm_seen if_clue if_flag if_value if_advancement if_score if_mod",
            "horror",
            "if_fear if_mobs if_lit if_lens if_hidden if_hunted if_hunter_sees");

    /** Of the parts of a talk that are not something the story does; by the words they are offered with. */
    private static final Map<String, String> TALK = ordered(
            "talk",
            "line choice choice_vote choice_head until act_mime wait reveal lead end",
            "film",
            "scene talk_camera animation teleport",
            "story",
            "quest branch set give spawn despawn checkpoint");

    /** A talk has a part of its own for the same. */
    private static final java.util.Set<String> SAID =
            java.util.Set.of("scene", "quest", "set", "teleport", "give", "reveal", "sound", "act", "act_player", "walk");

    private static Map<String, String> ordered(String... all) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < all.length; i += 2) out.put(all[i], all[i + 1]);
        return out;
    }

    static AddGroups scene() {
        List<Piece> all = new ArrayList<>(ScenePieces.everything());
        for (Piece p : ActionPieces.ACTIONS) all.add(inScene(p));
        all.removeIf(p -> TWICE.contains(p.name()));
        return sorted(all, SCENE);
    }

    /** All that can come next in a talk: its own parts, and everything a story can do as a part of its own (D150). */
    static AddGroups talk() {
        Map<String, List<Piece>> out = new LinkedHashMap<>();
        TALK.forEach((group, labels) -> {
            List<Piece> mine = new ArrayList<>();
            for (String l : labels.split(" "))
                NodePieces.ALL.stream().filter(p -> p.label().equals(l)).forEach(mine::add);
            out.put(group, mine);
        });
        out.put("sound", new ArrayList<>(NodePieces.ALL.stream().filter(p -> p.name().equals("sound")).toList()));
        List<Piece> later = out.remove("story");
        actions().groups().forEach((group, all) -> {
            List<Piece> mine = out.computeIfAbsent(group.equals("when") ? "story" : group, g ->
                    g.equals("story") ? later : new ArrayList<>());
            all.stream().filter(p -> !SAID.contains(p.name())).map(AddGroups::inTalk).forEach(mine::add);
        });
        return new AddGroups(out);
    }

    /** What the player does in a step of the game, the usual first (D215). */
    static AddGroups steps() {
        Map<String, List<Piece>> all = talk().groups(), out = new LinkedHashMap<>();
        List<String> order = new ArrayList<>(List.of("way", "story", "fight", "riddle", "sleuth"));
        all.keySet().stream().filter(g -> !order.contains(g)).forEach(order::add);
        for (String group : order) {
            List<Piece> mine = new ArrayList<>(
                    all.getOrDefault(group, List.of()).stream().filter(AddGroups::waits).toList());
            if (group.equals("story")) // in a talk there is another part for it, which does not wait
                ActionPieces.ACTIONS.stream().filter(p -> p.name().equals("quest")).map(AddGroups::inTalk).forEach(mine::add);
            if (!mine.isEmpty()) out.put(group, mine);
        }
        return new AddGroups(out);
    }

    /** The script waits until the player is through with it. */
    static boolean waits(Piece p) {
        if (!p.name().startsWith(DO)) return p.name().equals("until") || p.name().equals("scene");
        if (p.name().endsWith("_off") || p.name().equals(DO + "move") || p.name().equals(DO + "mover")) return false; // the second is only put there
        return Steps.KINDS.stream().anyMatch(k -> p.json().contains("[{\"type\":\"" + k + "\""));
    }

    private static Piece inTalk(Piece p) {
        return new Piece(
                DO + p.name(), p.label(), "{\"id\":\"@id\",\"type\":\"do\",\"do\":[" + p.json() + "],\"next\":\"end\"}");
    }

    static AddGroups actions() {
        return sorted(ActionPieces.ACTIONS, ACTIONS);
    }

    /** @param of what one of the conditions makes: a field, a way of a branch */
    static AddGroups conditions(List<Piece> of) {
        return sorted(of, CONDITIONS);
    }

    private static AddGroups sorted(List<Piece> all, Map<String, String> order) {
        Map<String, List<Piece>> out = new LinkedHashMap<>();
        List<Piece> left = new ArrayList<>(all);
        order.forEach((group, names) -> {
            List<Piece> mine = new ArrayList<>();
            for (String n : names.split(" "))
                all.stream().filter(p -> p.name().equals(n) || p.label().equals(n) && ConditionPieces.is(p)).findFirst().ifPresent(p -> {
                    mine.add(p);
                    left.remove(p);
                });
            out.put(group, mine);
        });
        if (!left.isEmpty()) out.put("more", left);
        return new AddGroups(out);
    }

    /** An action of the story as a key of a scene: its place is in the scene, some steps ahead. */
    private static Piece inScene(Piece p) {
        String json = p.json().replace(",\"anchor\":\"@anchor\"", "").replace("\"pos\":[0,0,0]", "\"pos\":[6,0,0]");
        boolean last = p.name().equals("wounded");
        return new Piece(
                last ? "wounded_after" : DO + p.name(), p.label(), "{\"t\":0,\"action\":\"do\",\"do\":[" + json + "]}");
    }

    /** What moves the player goes on after the film, so it begins with its last moment. */
    static boolean atEnd(Piece p) {
        return p.name().equals("wounded_after");
    }

    /** What the author surely wants to pick at once, or null. */
    static String asks(Piece p) {
        return switch (p.name()) {
            case "anim" -> "anim";
            case "audio" -> "sound";
            case "effect", "effect_on" -> "effect";
            case "particle" -> "particle";
            case "block" -> "block";
            case "hold" -> "item";
            case "filter" -> "look";
            case "weather" -> "weather";
            case "dialogue" -> "dialogue";
            case "do_quest", "quest" -> "quest";
            case "do_scene", "scene" -> "scene";
            case "do_note" -> "note";
            case "do_give" -> "item";
            default -> null;
        };
    }

    static Icon icon(String group) {
        return switch (group) {
            case "people" -> Icon.NPC;
            case "bond" -> Icon.STAR;
            case "far" -> Icon.TALK;
            case "map" -> Icon.WORLD;
            case "reel" -> Icon.PLAY;
            case "grow" -> Icon.PEAK;
            case "camera", "film" -> Icon.CAMERA;
            case "talk" -> Icon.TALK;
            case "words" -> Icon.TEXT;
            case "sound" -> Icon.SOUND;
            case "horror" -> Icon.ALERT;
            case "body" -> Icon.BONE;
            case "dream" -> Icon.EYE;
            case "screen" -> Icon.EYE;
            case "things" -> Icon.THING;
            case "choice" -> Icon.CHOICE;
            case "world" -> Icon.WORLD;
            case "fight" -> Icon.KILL;
            case "when", "moment" -> Icon.WAIT;
            case "me" -> Icon.FACE;
            case "place" -> Icon.REACH;
            case "riddle" -> Icon.RIDDLE;
            case "sleuth" -> Icon.SEARCH;
            case "way" -> Icon.PEAK;
            case "story" -> Icon.QUEST;
            default -> Icon.PLUS;
        };
    }
}
