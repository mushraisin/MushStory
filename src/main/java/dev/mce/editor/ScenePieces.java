package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Ready tracks, keys and key fields for scenes (D21); same notation as {@link Pieces}. */
final class ScenePieces {
    private ScenePieces() {}

    private static final Piece CAMERA = p("camera", "{'t':0,'pos':[-4,2.5,0],'target':'player'}");
    private static final Piece EYES = p("eyes", "{'t':0,'target':'player','perspective':'first','fov':80}");
    private static final Piece EYES_OF = p("eyes_of", "{'t':0,'target':'actor:@actor','perspective':'first','fov':75}");
    private static final Piece SMOOTH =
            p("smooth_move", "{'t':0,'pos':[-4,2,0],'target':'player','smooth':true,'sway':0.5}");
    private static final Piece SUBTITLE = p("subtitle", "{'t':0,'text':'@text','ticks':60}");
    private static final Piece TEXT = p("screen_text", "{'t':0,'text':'@text','ticks':60}");
    private static final Piece AUDIO = p("audio", "{'t':0,'sound':'minecraft:block.bell.use'}");
    private static final Piece SKY = p("sky", "{'t':0,'look':'ash'}");
    private static final Piece PLANET = p("planet", "{'t':0,'near':0.3,'up':30}");
    private static final Piece ACTOR = p("actor", "{'t':0,'pos':[2,0,0]}");
    private static final Piece BESIDE = p("beside", "{'t':0,'with':'player','pos':[0,0,0.8],'rot':[0,0,0]}");
    private static final Piece ANIM = p("anim", "{'t':0,'anim':'mce:wave'}");

    private static final Piece POSE = p("pose_key", "{'t':0,'rot':{'right_arm':[-90,0,0]}}");
    private static final Piece FREE = p("pose_free", "{'t':0,'free':true}");

    private static final List<Piece> EVENTS = List.of(
            p("fade", "{'t':0,'action':'fade','in':20,'hold':10,'out':20}"),
            p("flash", "{'t':0,'action':'flash','ticks':6}"),
            p("shake", "{'t':0,'action':'shake','power':0.3,'ticks':15}"),
            p(
                    "particle",
                    "{'t':0,'action':'particle','particle':'minecraft:happy_villager','pos':[0,1,0],'count':20,'spread':0.5}"),
            p("effect", "{'t':0,'action':'effect','effect':'mce:magic','pos':[2,0,0]}"),
            p("effect_on", "{'t':0,'action':'effect','effect':'mce:stardust','on':'player','at':'right_hand'}"),
            p("dialogue", "{'t':0,'action':'dialogue','dialogue':'@dialogue'}"),
            p("hold", "hold_item", "{'t':0,'action':'hold','actor':'player','item':'minecraft:lantern'}"),
            p("touch", "{'t':0,'action':'touch','actor':'@actor','to':'player','at':'right_shoulder','ticks':40}"),
            p(
                    "handshake",
                    "{'t':0,'action':'touch','actor':'@actor','to':'player','at':'right_hand','mutual':true,'ticks':40}"),
            p(
                    "hug",
                    "{'t':0,'action':'touch','actor':'@actor','hand':'both','to':'player','at':'back','mutual':true,'ticks':60}"),
            p("do", "do_actions", "{'t':0,'action':'do','do':[{'type':'title','text':'@text'}]}"),
            p("set", "{'t':0,'action':'set','var':'@variable','value':true}"),
            p("checkpoint", "{'t':0,'action':'checkpoint','name':'@id'}"));

    private static final List<Piece> WORLD = List.of(
            p("time", "{'t':0,'action':'time','time':13000}"),
            p("weather", "{'t':0,'action':'weather','weather':'rain'}"),
            p("block", "{'t':0,'action':'block','pos':[2,0,0],'block':'minecraft:lantern'}"));

    private static final Map<String, List<Piece>> KEYS = Map.ofEntries(
            Map.entry("camera", List.of(CAMERA, EYES, EYES_OF, SMOOTH)),
            Map.entry("subtitle", List.of(SUBTITLE)),
            Map.entry("text", List.of(TEXT)),
            Map.entry("audio", List.of(AUDIO)),
            Map.entry("sky", List.of(SKY)),
            Map.entry("planet", List.of(PLANET)),
            Map.entry("actor", List.of(ACTOR, BESIDE)),
            Map.entry("anim", List.of(ANIM)),
            Map.entry("pose", List.of(POSE, FREE)),
            Map.entry("prop", PropPieces.KEYS),
            Map.entry(
                    "event",
                    java.util.stream.Stream.concat(EVENTS.stream(), ControlPieces.KEYS.stream())
                            .toList()),
            Map.entry("world", WORLD));

    private static Piece track(String name, String type, String target, String key) {
        String to = target.isEmpty() ? "" : "'target':'" + target + "',";
        return p(name, "{'type':'" + type + "'," + to + "'keys':[" + key + "]}");
    }

    static final List<Piece> TRACKS = List.of(
            track("camera", "camera", "", CAMERA.json()),
            track("eyes", "camera", "", EYES.json()),
            track("subtitle", "subtitle", "", SUBTITLE.json()),
            track("screen_text", "text", "", TEXT.json()),
            track("actor", "actor", "@actor", ACTOR.json()),
            track("move_player", "actor", "player", "{'t':0,'pos':[0,0,0]}"),
            track("anim", "anim", "player", ANIM.json()),
            track("pose_track", "pose", "player", POSE.json()),
            track("audio", "audio", "", AUDIO.json()),
            track("event", "event", "", EVENTS.get(0).json()),
            track("world", "world", "", WORLD.get(0).json()),
            PropPieces.TRACK,
            track("sky", "sky", "", SKY.json()),
            track("planet", "planet", "planet", PLANET.json()));

    /** Actions that belong to the track of the world; all others are effects. */
    static final java.util.Set<String> WORLDLY = java.util.Set.of("time", "weather", "block");

    /** All that can be put into a scene in one list: tracks, and effects without a word about their tracks. */
    static List<Piece> everything() {
        List<Piece> out = new java.util.ArrayList<>(TRACKS);
        out.removeIf(p -> p.name().equals("event") || p.name().equals("world"));
        out.addAll(1, List.of(PropPieces.TRACK, PropPieces.CHOICE));
        out.addAll(KEYS.get("event"));
        out.addAll(WORLD);
        return out.stream().distinct().toList();
    }

    static final List<Piece> ACTORS = List.of(p("actor", "{'id':'@id','npc':'@npc','spawn':[2,0,0]}"));

    private static final Piece EASE = p("ease", "'linear'");
    private static final Piece COLOR = p("color", "'#000000'");

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry("track", List.of(p("muted", "true"))),
            Map.entry("scene_actor", List.of(p("spawn", "[2,0,0]"), p("despawnAtEnd", "false"))),
            Map.entry(
                    "key:camera",
                    List.of(
                            p("cut", "true"),
                            p("fov", "50"),
                            p("hold", "20"),
                            EASE,
                            p("target", "'player'"),
                            p("perspective", "'first'"),
                            p("follow", "true"),
                            p("offset", "[-3,1,0]"),
                            p("pos", "[-4,2.5,0]"),
                            p("rot", "[10,0,0]"),
                            p("smooth", "true"),
                            p("sway", "0.5"),
                            p("shot", "'wide'"))),
            Map.entry("key:subtitle", List.of(p("speaker", "'@npc'"), p("mood", "'happy'"))),
            Map.entry(
                    "key:text",
                    List.of(
                            p("at", "[0.5,0.5]"),
                            p("size", "2.0"),
                            p("color", "'#ffffff'"),
                            p("align", "'left'"),
                            p("comes", "'letters'"),
                            p("fadeIn", "10"),
                            p("fadeOut", "10"),
                            p("gap", "2.0"),
                            p("wide", "0.6"),
                            p("bold", "true"),
                            p("shade", "false"))),
            Map.entry(
                    "key:audio",
                    List.of(
                            p("volume", "1.0"),
                            p("pitch", "1.0"),
                            p("fadeIn", "20"),
                            p("fadeOut", "20"),
                            p("category", "'music'"),
                            p("duck", "0.3"),
                            p("from", "20"),
                            p("ticks", "100"),
                            p("pos", "[2,0,0]"))),
            Map.entry(
                    "key:sky",
                    List.of(
                            p("clouds", "0.4"),
                            p("haze", "200"),
                            p("turn", "20"),
                            p("stars", "1.0"),
                            p("glow", "'#ffb070'"),
                            p("light", "'#f09070'"),
                            p("low", "'#ee9a68'"),
                            p("middle", "'#a83a26'"),
                            p("high", "'#3c0e0c'"),
                            EASE)),
            Map.entry(
                    "key:planet",
                    List.of(
                            p("near", "0.3"),
                            p("turn", "20"),
                            p("up", "30"),
                            p("spin", "90"),
                            p("tilt", "20"),
                            p("sun", "60"),
                            p("crack", "0.5"),
                            p("mist", "0.3"),
                            p("tone", "0.75"),
                            p("lights", "1.0"),
                            p("air", "'#bcd8ff'"),
                            p("land", "'burnt'"),
                            p("size", "256"),
                            p("hidden", "true"),
                            EASE)),
            Map.entry(
                    "key:actor",
                    List.of(
                            p("rot", "[0,0,0]"),
                            p("lookAt", "'player'"),
                            EASE,
                            p("smooth", "true"),
                            p("gait", "'mce:sneak'"),
                            p("with", "'player'"))),
            Map.entry(
                    "key:anim",
                    List.of(
                            p("loop", "true"),
                            p("speed", "1.0"),
                            p("part", "'upper'"),
                            p("mirror", "true"),
                            p("from", "10"),
                            p("blend", "10"))),
            Map.entry(
                    "key:pose",
                    List.of(
                            p("rot", "{'right_arm':[-90,0,0]}"),
                            p("pos", "{'root':[0,-2,0]}"),
                            p("face", "{'mouth':[0,0.6,0]}"),
                            p("facePos", "{'right_brow':[0,0.5,0]}"),
                            p("faceSize", "{'mouth':[1.3,1,1]}"),
                            EASE,
                            p("free", "true"))),
            Map.entry("key:hold", List.of(p("off", "true"))),
            Map.entry(
                    "key:touch",
                    List.of(
                            p("hand", "'left'"),
                            p("mutual", "true"),
                            p("pos", "[0,1,0]"),
                            p("offset", "[0,0,0]"),
                            p("blend", "10"))),
            Map.entry("key:fade", List.of(COLOR, p("in", "20"), p("hold", "10"), p("out", "20"))),
            Map.entry("key:flash", List.of(COLOR)),
            Map.entry("key:particle", List.of(p("count", "20"), p("spread", "0.5"))),
            Map.entry("key:set", List.of(p("op", "'='"))),
            Map.entry("key:dialogue", List.of(p("wait", "false"))));

    /** Keys for the track that holds the list at {@code path} ({@code tracks[2].keys}). */
    static List<Piece> keys(DocTree tree, String path) {
        return KEYS.getOrDefault(trackType(tree, path), List.of());
    }

    static String trackType(DocTree tree, String path) {
        int track = Integer.parseInt(path.substring(path.indexOf('[') + 1, path.indexOf(']')));
        return SceneKeys.track(tree.doc, track).get("type").getAsString();
    }
}
