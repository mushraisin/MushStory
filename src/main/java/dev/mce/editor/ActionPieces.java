package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Actions of triggers, answers, quests and scenes (D20, D42); same notation as {@link Pieces}. */
final class ActionPieces {
    private ActionPieces() {}
    private static final List<Piece> MAIN = List.of(
            p("message", "{'type':'message','text':'@text'}"),
            p("note", "{'type':'note','note':'@note'}"),
            p("realm_open", "{'type':'realm','realm':'@realm','be':'open'}"),
            p("realm_lock", "{'type':'realm','realm':'@realm','be':'lock'}"),
            p("realm_hide", "{'type':'realm','realm':'@realm','be':'hide'}"),
            p("realm_go", "{'type':'realm','realm':'@realm','be':'go'}"),
            p("realms", "{'type':'realms'}"),
            p("title", "{'type':'title','text':'@text'}"),
            p("screen_text", "{'type':'screen_text','text':'@say_words','at':'lower'}"),
            p("code", "{'type':'code','text':'@say_code','answer':'1234','right':[{'type':'message','text':'@say_solved'}]}"),
            p(
                    "examine",
                    "{'type':'examine','item':'minecraft:clock','text':'@text','details':[{'side':'back','text':'@text'}]}"),
            p("door", "{'type':'door','pos':[0,0,0],'anchor':'@anchor'}"),
            p("block", "{'type':'block','pos':[0,0,0],'anchor':'@anchor','block':'minecraft:lantern'}"),
            p("sound", "{'type':'sound','sound':'minecraft:block.bell.use'}"),
            p("music", "{'type':'music','sound':'minecraft:music_disc.cat'}"),
            p("music_off", "{'type':'music'}"),
            p("filter", "{'type':'filter','look':'night'}"),
            p("filter_off", "{'type':'filter'}"),
            p("effect", "{'type':'effect','effect':'mce:magic'}"),
            p("effect_npc", "{'type':'effect','effect':'mce:hearts','npc':'@npc','at':'head'}"),
            p("give", "{'type':'give','item':'minecraft:bread','count':1}"),
            p("quest", "{'type':'quest','quest':'@quest','action':'start'}"),
            p("set", "{'type':'set','var':'@variable','value':true}"),
            p("dialogue", "{'type':'dialogue','dialogue':'@dialogue'}"),
            p("scene", "{'type':'scene','scene':'@scene'}"),
            p("chapter", "{'type':'chapter','chapter':'@chapter'}"),
            p("ending", "{'type':'ending','ending':'@ending'}"),
            p("reveal", "{'type':'reveal','npc':'@npc'}"),
            p("together", "{'type':'together','npc':'@npc','how':'hand'}"),
            p("teleport", "{'type':'teleport','pos':[0,0,0],'anchor':'@anchor'}"),
            p("walk", "{'type':'walk','npc':'@npc','pos':[0,0,0],'anchor':'@anchor'}"),
            p("act", "{'type':'act','npc':'@npc','anim':'mce:wave'}"),
            p("wear", "{'type':'wear','npc':'@npc','wears':['minecraft:iron_helmet']}"),
            p("wear_off", "{'type':'wear','npc':'@npc'}"),
            p("face_on", "{'type':'face','npc':'@npc','mood':'sad'}"),
            p("face_off", "{'type':'face','npc':'@npc'}"),
            p("dress", "{'type':'dress','npc':'@npc','model':{'kind':'player','skin':'" + EditorKnown.OURS + "wide/guard_m.png'}}"),
            p("dress_off", "{'type':'dress','npc':'@npc'}"),
            p("dress_player", "{'type':'dress','model':{'kind':'player','skin':'" + EditorKnown.OURS + "wide/guard_m.png'}}"),
            p("dress_player_off", "{'type':'dress'}"),
            p("act_player", "{'type':'act','anim':'mce:wave'}"),
            p(
                    "wounded",
                    "{'type':'move','gait':'mce:limp','idle':'mce:wounded','speed':0.45,'pos':[0,0,0],'anchor':'@anchor','text':'@say_reach','then':[{'type':'message','text':'@say_there'}]}"),
            p("heart", "{'type':'heart','rate':90}"),
            p("heart_stop", "{'type':'heart_stop'}"),
            p("go", "go_to", "{'type':'move','pos':[0,0,12],'text':'@text'}"),
            p("move", "{'type':'move','gait':'mce:sneak','speed':0.6}"),
            p("move_free", "{'type':'move_free'}"),
            p("companion", "{'type':'companion','npc':'@npc','health':30,'damage':4,'item':'minecraft:iron_sword'}"),
            p("companion_stop", "{'type':'companion_stop'}"),
            p("climb", "{'type':'climb','seconds':8}"),
            p("climb_off", "{'type':'climb','on':false}"),
            p("hook", "{'type':'hook','length':20}"),
            p("swing", "{'type':'hook','length':14,'pull':false}"),
            p("hook_off", "{'type':'hook','on':false}"),
            p(
                    "ride",
                    "{'type':'ride','path':[[0,0,0],[20,0,0]],'anchor':'@anchor','carrier':'minecraft:minecart','speed':7,'then':[{'type':'message','text':'@say_there'}]}"),
            p(
                    "fly",
                    "{'type':'ride','path':[[0,0,0],[14,8,4],[30,10,0]],'anchor':'@anchor','carrier':'minecraft:ender_dragon','speed':12,'then':[{'type':'message','text':'@say_there'}]}"),
            p("zip", "{'type':'ride','path':[[0,6,0],[24,3,0]],'anchor':'@anchor','carrier':'rope','speed':10}"),
            p("air", "{'type':'air','seconds':40}"),
            p("air_off", "{'type':'air','on':false}"),
            p("current", "{'type':'current','path':[[0,0,0],[12,0,0]],'anchor':'@anchor','width':3,'power':3}"),
            p(
                    "wind",
                    "{'type':'current','name':'wind','path':[[0,1,0],[12,1,0]],'anchor':'@anchor','width':3,'power':3,'water':false}"),
            p("current_off", "{'type':'current','on':false}"),
            p("clue", "{'type':'clue','id':'knife','text':'@say_clue','item':'minecraft:iron_sword'}"),
            p("clue_off", "{'type':'clue','on':false,'id':'knife'}"),
            p(
                    "board",
                    "{'type':'board','title':'@say_case','clues':['knife','letter','coat'],'links':[{'a':'knife','b':'coat'}],'solved':[{'type':'message','text':'@say_solved'}]}"),
            p(
                    "inquiry",
                    "{'type':'inquiry','npc':'@npc','claims':[{'text':'@say_true'},{'text':'@say_lie','lie':true}],'won':[{'type':'message','text':'@say_caught_lie'}],'lost':[{'type':'message','text':'@say_silent'}]}"),
            p("board_off", "{'type':'board','on':false}"),
            p("photo", "{'type':'photo','subjects':[{'id':'picture','text':'@say_photo','npc':'@npc'}]}"),
            p("photo_off", "{'type':'photo','on':false}"),
            p(
                    "vision",
                    "{'type':'vision','traces':[{'path':[[1,0,0],[9,0,0]],'anchor':'@anchor','text':'@say_trace'}]}"),
            p(
                    "beams",
                    "{'type':'beams','anchor':'@anchor','from':{'pos':[4,0,3],'turn':270},'mirrors':[{'pos':[4,0,-3],'turn':270}],'crystals':[{'pos':[9,0,-3]}],'solved':[{'type':'message','text':'@say_light'}]}"),
            p("beams_off", "{'type':'beams','on':false}"),
            p("lock", "{'type':'lock','level':2,'picks':3,'solved':[{'type':'message','text':'@say_open'}]}"),
            p("melody", "{'type':'melody','notes':[1,3,5,3],'solved':[{'type':'message','text':'@say_music'}]}"),
            p("unearth", "{'type':'unearth','item':'minecraft:clock','tags':[{'at':[0.5,0.45],'text':'@say_tag'}],'solved':[{'type':'message','text':'@say_solved'}]}"),
            p("shadow", "{'type':'shadow','pictures':['key','moth'],'solved':[{'type':'message','text':'@say_solved'}]}"),
            p("rune", "{'type':'rune','shape':'triangle','solved':[{'type':'message','text':'@say_rune'}]}"),
            p(
                    "duel",
                    "{'type':'duel','npc':'@npc','lives':3,'foe':3,'item':'minecraft:iron_sword','won':[{'type':'message','text':'@say_won'}]}"),
            p("skills", "{'type':'skills','dodge':true,'block':true}"),
            p(
                    "chase",
                    "{'type':'chase','kind':'collapse','path':[[0,0,0],[20,0,0]],'anchor':'@anchor','speed':4.4,'then':[{'type':'message','text':'@say_escaped'}],'caught':[{'type':'message','text':'@say_caught'}]}"),
            p(
                    "boss",
                    "{'type':'boss','npc':'@npc','health':60,'damage':5,'item':'minecraft:iron_axe','phases':[{'moves':[{'kind':'strike'},{'kind':'leap'}]},{'below':50,'pause':15,'moves':[{'kind':'charge'},{'kind':'spin'},{'kind':'wave'}]}],'won':[{'type':'message','text':'@say_won'}]}"),
            p("later", "{'type':'later','ticks':60,'do':[{'type':'message','text':'@text'}]}"),
            p(
                    "await",
                    "{'type':'later','until':{'fn':'weather','is':'rain'},'do':[{'type':'message','text':'@text'}]}"),
            p("signal", "{'type':'signal','name':'my_signal'}"),
            p("word", "{'type':'word','text':'@say_your_name','into':'@variable'}"),
            p("timer", "{'type':'timer','ticks':600,'text':'@text','do':[{'type':'message','text':'@text'}]}"),
            p("timer_stop", "{'type':'timer_stop'}"),
            p(
                    "random",
                    "{'type':'random','chances':[{'do':[{'type':'message','text':'@text'}]},{'do':[{'type':'message','text':'@text'}]}]}"),
            p("shop", "{'type':'shop','text':'@text','goods':[{'item':'minecraft:bread','price':1}]}"),
            p(
                    "check",
                    "{'type':'check','if':{'fn':'flag','id':'@variable'},'then':[{'type':'message','text':'@text'}]}"),
            p("function", "{'type':'function','function':'@function'}"));

    static final List<Piece> ACTIONS = java.util.stream.Stream.of(
                    MAIN,
                    RealmPieces.ACTIONS,
                    InnerPieces.ACTIONS,
                    HuntPieces.ACTIONS,
                    UnseenPieces.ACTIONS,
                    GlassPieces.ACTIONS,
                    LensPieces.ACTIONS,
                    ErrandPieces.ACTIONS,
                    CampPieces.ACTIONS,
                    FarPieces.ACTIONS,
                    MapPieces.ACTIONS,
                    ReelPieces.ACTIONS,
                    ComicPieces.ACTIONS,
                    PanelPieces.ACTIONS,
                    GrowPieces.ACTIONS,
                    RolePieces.ACTIONS,
                    FolkPieces.ACTIONS,
                    MoneyPieces.ACTIONS,
                    JourneyPieces.ACTIONS,
                    GroundPieces.ACTIONS,
                    ForcePieces.ACTIONS,
                    DefendPieces.ACTIONS,
                    HappeningPieces.ACTIONS,
                    MoverPieces.ACTIONS,
                    TerrainPieces.ACTIONS,
                    PowerPieces.ACTIONS,
                    HorrorPieces.ACTIONS,
                    LoosePieces.ACTIONS)
            .flatMap(List::stream)
            .toList();

    /** What stands in the lists of actions, when it is no action itself. */
    static final Map<String, List<Piece>> ITEMS = Map.ofEntries(
            Map.entry("chances", List.of(p("chance", "{'do':[{'type':'message','text':'@text'}]}"))),
            Map.entry("goods", List.of(p("ware", "{'item':'minecraft:bread','price':1}"))),
            Map.entry("waves", DefendPieces.WAVES),
            Map.entry("stages", HappeningPieces.STAGES),
            Map.entry("stops", MoverPieces.STOPS),
            Map.entry("foes", DefendPieces.FOES),
            Map.entry("phases", List.of(p("phase", "{'below':25,'pause':10,'moves':[{'kind':'rain'}]}"))),
            Map.entry("visions", List.of(p("vision", "{'kind':'eyes','from':40,'every':15}"))),
            Map.entry("sizes", List.of(p("sized", "{'item':'minecraft:book','width':1,'height':2}"))),
            Map.entry("packs", List.of(p("pack", "{'item':'minecraft:bundle','width':5,'height':3}"))),
            Map.entry("belts", List.of(p("girdle", "{'item':'minecraft:lead','weapons':1,'lights':1,'slots':0}"))),
            Map.entry("people", List.of(CampPieces.GUEST)),
            Map.entry("night", CampPieces.NIGHT),
            Map.entry("places", MapPieces.PLACES),
            Map.entry("lines", ReelPieces.LINES),
            Map.entry("panels", ComicPieces.PANELS),
            Map.entry("parts", PanelPieces.PARTS),
            Map.entry("hides", PanelPieces.HIDES),
            Map.entry("blocks", HuntPieces.BLOCKS),
            Map.entry("poses", UnseenPieces.POSES),
            Map.entry("rounds", GlassPieces.ROUNDS),
            Map.entry("hidden", LensPieces.HIDDEN),
            Map.entry("wants", HandPieces.WANTS),
            Map.entry("steps", ErrandPieces.STEPS),
            Map.entry("skills", GrowPieces.SKILLS),
            Map.entry("gives", GrowPieces.GIVES),
            Map.entry("kinds", GrowPieces.KINDS),
            Map.entry("deeds", GrowPieces.DEEDS),
            Map.entry("words", ComicPieces.WORDS),
            Map.entry("contacts", FarPieces.CONTACTS),
            Map.entry("harms", List.of(p("harm", "{'by':'minecraft:wolf'}"))),
            Map.entry("cures", InnerPieces.CURES),
            Map.entry("cast", List.of(p("hero", "{'hero':'@npc'}"))),
            Map.entry("items", List.of(p("thing", "{'item':'minecraft:bread','count':1}"))),
            Map.entry("moves", List.of(p("blow", "{'kind':'leap'}"))),
            Map.entry("changes", List.of(p("change", "{'require':{'fn':'flag','id':'@variable'},'state':'open'}"))),
            Map.entry("only", List.of(p("realm_one", "'@realm'"))),
            Map.entry("tags", List.of(p("tag", "{'at':[0.5,0.5],'text':'@text'}"))),
            Map.entry("details", List.of(p("detail", "{'side':'back','text':'@text'}"))),
            Map.entry("links", List.of(p("link", "{'a':'knife','b':'coat'}"))),
            Map.entry(
                    "claims", List.of(p("claim", "{'text':'@text','lie':true}"), p("claim_true", "{'text':'@text'}"))),
            Map.entry("subjects", List.of(p("subject", "{'id':'picture','text':'@text','npc':'@npc'}"))),
            Map.entry("mirrors", List.of(p("mirror", "one_mirror", "{'pos':[0,0,6],'turn':0}"))),
            Map.entry("crystals", List.of(p("crystal", "{'pos':[-6,0,6]}"))),
            Map.entry(
                    "traces",
                    List.of(
                            p("trace", "{'path':[[0,0,0],[6,0,0]],'anchor':'@anchor'}"),
                            p("mark", "{'path':[[0,0,0]],'anchor':'@anchor','text':'@text'}"))));

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry("doc:note", List.of(p("from", "note_from", "'@text'"), p("look", "note_look", "'stone'"))),
            Map.entry("doc:realm", Piece.join(List.of(
                    p("about", "realm_about", "'@text'"),
                    p("anchor", "realm_anchor", "'@anchor'"),
                    p("color", "'#6fb4ff'"),
                    p("item", "realm_item", "'minecraft:grass_block'"),
                    p("state", "realm_state", "'locked'"),
                    p("shut", "'@text'"),
                    p("changes", "[{'require':{'fn':'flag','id':'@variable'},'state':'open'}]"),
                    p("first", "[{'type':'message','text':'@text'}]"),
                    p("enter", "[{'type':'message','text':'@text'}]")), Piece.join(WorldPieces.ALL, Pieces.condition("require")))),
            Map.entry("realm_change", List.of(
                    p("name", "realm_name", "'@text'"),
                    p("about", "realm_about", "'@text'"),
                    p("anchor", "realm_anchor", "'@anchor'"),
                    p("state", "realm_state", "'open'"),
                    p("color", "'#ff7b7b'"),
                    p("item", "realm_item", "'minecraft:netherrack'"),
                    p("shut", "'@text'"))),
            Map.entry("action:realm", List.of(p("all", "true"))),
            Map.entry("action:realms", List.of(p("title", "realms_title", "'@text'"), p("only", "realms_only", "['@realm']"))),
            Map.entry("action:note", List.of(p("open", "false"))),
            Map.entry(
                    "action:screen_text",
                    List.of(
                            p("at", "text_at", "'top'"),
                            p("size", "text_size", "2.0"),
                            p("color", "'#ffffff'"),
                            p("ticks", "80"),
                            p("align", "text_align", "'left'"),
                            p("comes", "text_comes", "'letters'"),
                            p("fadeIn", "text_in", "10"),
                            p("fadeOut", "text_out", "10"),
                            p("gap", "text_gap", "2.0"),
                            p("wide", "text_wide", "0.6"),
                            p("bold", "text_bold", "true"),
                            p("shade", "text_shade", "false"))),
            Map.entry("action:title", List.of(p("sub", "'@text'"), p("ticks", "90"))),
            Map.entry(
                    "action:code",
                    List.of(
                            p("look", "'rings'"),
                            p("tries", "3"),
                            p("right", "[{'type':'message','text':'@text'}]"),
                            p("wrong", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:shop", List.of(p("look", "'hold'"), p("anchor", "corner", "'@anchor'"), p("npc", "'@npc'"), p("friends", "20"))),
            Map.entry("action:door", List.of(p("open", "false"), p("anchor", "'@anchor'"))),
            Map.entry("action:block", List.of(p("anchor", "'@anchor'"))),
            Map.entry("action:sound", List.of(p("volume", "1.0"), p("pitch", "1.0"))),
            Map.entry(
                    "action:walk",
                    List.of(
                            p("anchor", "'@anchor'"),
                            p("speed", "1.0"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:act", List.of(p("npc", "'@npc'"), p("anim", "'mce:wave'"), p("loop", "true"))),
            Map.entry(
                    "action:examine",
                    List.of(
                            p("text", "'@text'"),
                            p("side", "'back'"),
                            p("secret", "'@text'"),
                            p("details", "[{'side':'back','text':'@text'}]"),
                            p("found", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:companion",
                    List.of(
                            p("item", "'minecraft:iron_sword'"),
                            p("orders", "orders_no", "false"),
                            p("lost", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:companion_stop", List.of(p("npc", "'@npc'"))),
            Map.entry(
                    "action:climb",
                    List.of(
                            p("seconds", "climb_time", "8.0"),
                            p("only", "climb_only", "'minecraft:mossy_cobblestone'"))),
            Map.entry(
                    "action:hook",
                    List.of(
                            p("length", "20.0"),
                            p("pull", "hook_swing", "false"),
                            p("only", "hook_only", "'#minecraft:logs'"),
                            p("item", "hook_item", "'minecraft:lead'"))),
            Map.entry("action:air", List.of(p("seconds", "air_time", "40.0"))),
            Map.entry(
                    "action:current",
                    List.of(
                            p("name", "stream_name", "'stream'"),
                            p("width", "3.0"),
                            p("power", "stream_power", "3.0"),
                            p("water", "stream_dry", "false"),
                            p("anchor", "'@anchor'"))),
            Map.entry(
                    "action:ride",
                    List.of(
                            p("speed", "7.0"),
                            p("width", "ride_width", "2.0"),
                            p("npc", "ride_npc", "'@npc'"),
                            p("anchor", "'@anchor'"),
                            p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:clue", List.of(p("item", "clue_item", "'minecraft:iron_sword'"))),
            Map.entry(
                    "action:board",
                    List.of(
                            p("look", "'cabin'"),
                            p("anchor", "corner", "'@anchor'"),
                            p("links", "[{'a':'knife','b':'coat'}]"),
                            p("solved", "[{'type':'message','text':'@text'}]"))),
            Map.entry("link", List.of()),
            Map.entry(
                    "action:inquiry",
                    List.of(
                            p("patience", "3"),
                            p("intro", "inquiry_intro", "'@text'"),
                            p("won", "inquiry_won", "[{'type':'message','text':'@text'}]"),
                            p("lost", "inquiry_lost", "[{'type':'message','text':'@text'}]"))),
            Map.entry("claim", List.of(p("lie", "true"), p("proof", "'knife'"), p("truth", "'@text'"))),
            Map.entry("action:photo", List.of(p("subjects", "[{'id':'picture','text':'@text','npc':'@npc'}]"))),
            Map.entry(
                    "subject",
                    List.of(
                            p("npc", "photo_npc", "'@npc'"),
                            p("pos", "photo_pos", "[0.0,1.0,0.0]"),
                            p("anchor", "'@anchor'"),
                            p("far", "14.0"),
                            p("do", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:vision", List.of(p("traces", "[{'path':[[1,0,0],[9,0,0]],'anchor':'@anchor'}]"))),
            Map.entry(
                    "trace",
                    List.of(
                            p("text", "'@text'"),
                            p("color", "'#ff8a5c'"),
                            p("anchor", "'@anchor'"),
                            p("do", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:beams",
                    List.of(
                            p("anchor", "'@anchor'"),
                            p("mirrors", "[{'pos':[0,0,6],'turn':0}]"),
                            p("crystals", "[{'pos':[-6,0,6]}]"),
                            p("color", "'#8fe6ff'"),
                            p("name", "beams_name", "'beam_2'"),
                            p("solved", "[{'type':'message','text':'@text'}]"))),
            Map.entry("beam_from", List.of(p("turn", "0"))),
            Map.entry("mirror", List.of(p("turn", "0"))),
            Map.entry(
                    "action:lock",
                    List.of(
                            p("level", "2"),
                            p("picks", "3"),
                            p("item", "lock_item", "'minecraft:tripwire_hook'"),
                            p("solved", "[{'type':'message','text':'@text'}]"),
                            p("lost", "riddle_lost", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:melody",
                    List.of(
                            p("sound", "melody_sound", "'minecraft:block.note_block.bell'"),
                            p("pace", "9"),
                            p("tries", "3"),
                            p("solved", "[{'type':'message','text':'@text'}]"),
                            p("lost", "riddle_lost", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:unearth",
                    List.of(
                            p("cover", "unearth_cover", "'minecraft:sand'"),
                            p("tags", "unearth_tags", "[{'at':[0.5,0.5],'text':'@text'}]"),
                            p("solved", "[{'type':'message','text':'@text'}]"))),
            Map.entry("tag", List.of(p("text", "'@text'"), p("do", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:shadow",
                    List.of(
                            p("block", "shadow_block", "'minecraft:oak_planks'"),
                            p("hint", "shadow_hint", "false"),
                            p("solved", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "action:rune",
                    List.of(
                            p("shape", "'circle'"),
                            p("drawing", "[0.0,0.0,1.0,1.0]"),
                            p("hint", "rune_hint", "false"),
                            p("tries", "3"),
                            p("solved", "[{'type':'message','text':'@text'}]"),
                            p("lost", "riddle_lost", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:skills", List.of(p("power", "2.0"))),
            Map.entry(
                    "action:chase",
                    List.of(
                            p("speed", "4.4"),
                            p("grace", "60"),
                            p("width", "3.0"),
                            p("npc", "chase_npc", "'@npc'"),
                            p("anchor", "'@anchor'"),
                            p("then", "[{'type':'message','text':'@text'}]"),
                            p("caught", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:check", List.of(p("then", "[]"), p("else", "[]"))),
            Map.entry("action:timer", List.of(p("text", "'@text'"), p("do", "[]"), p("name", "timer_name", "'timer'"))),
            Map.entry(
                    "action:move",
                    List.of(
                            p("gait", "'mce:limp'"),
                            p("idle", "'mce:wounded'"),
                            p("speed", "0.5"),
                            p("perspective", "'third'"),
                            p("pos", "[0,0,0]"),
                            p("anchor", "'@anchor'"),
                            p("radius", "2.0"),
                            p("text", "'@text'"),
                            p("then", "[{'type':'message','text':'@text'}]"),
                            p("run", "true"),
                            p("jump", "true"),
                            p("blend", "40"))),
            Map.entry("action:heart_stop", List.of(p("blend", "60"))),
            Map.entry("action:move_free", List.of(p("blend", "30"))),
            Map.entry("action:timer_stop", List.of(p("name", "timer_name", "'timer'"))),
            Map.entry(
                    "detail",
                    List.of(p("side", "'back'"), p("text", "'@text'"), p("do", "[{'type':'message','text':'@text'}]"))),
            Map.entry(
                    "ware",
                    Piece.join(
                            List.of(
                                    p("count", "2"),
                                    p("price", "1"),
                                    p("pay", "'minecraft:emerald'"),
                                    p("limit", "3"),
                                    p("do", "[{'type':'message','text':'@text'}]")),
                            ConditionPieces.of("require"))),
            Map.entry("action:music", List.of(p("volume", "0.6"), p("fade", "60"))),
            Map.entry(
                    "action:filter",
                    List.of(
                            p("look", "filter_look", "'night'"),
                            p("power", "0.7"),
                            p("color", "'#7aa0ff'"),
                            p("blend", "20"),
                            p("ticks", "100"))),
            Map.entry("action:give", List.of(p("take", "true"), p("count", "1"))),
            Map.entry("action:set", List.of(p("op", "'='"))),
            Map.entry("action:later", Piece.join(List.of(p("ticks", "60")), ConditionPieces.of("until"))),
            Map.entry("action:wear", List.of(p("wears", "['minecraft:iron_helmet']"))),
            Map.entry("action:face", List.of(p("mood", "'happy'"), p("anim", "face_anim", "'mce:face_smile'"), p("seconds", "5.0"))),
            Map.entry("action:dress", List.of(p("npc", "'@npc'"), p("model", "{'kind':'player'}"))),
            Map.entry("action:signal", List.of(p("all", "true"))),
            Map.entry(
                    "action:word",
                    List.of(p("longest", "16"), p("then", "[{'type':'message','text':'@text'}]"))),
            Map.entry("action:quest", List.of(p("objective", "'goal'"))),
            Map.entry("action:teleport", List.of(p("anchor", "'@anchor'"), p("rot", "[0,0,0]"))),
            Map.entry(
                    "action:together",
                    List.of(p("npc", "'@npc'"), p("item", "'minecraft:bread'"), p("count", "1"), p("free", "false"))));
}
