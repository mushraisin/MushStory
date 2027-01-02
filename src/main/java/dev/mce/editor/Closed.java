package dev.mce.editor;

import static dev.mce.editor.Suggest.comic;
import static dev.mce.editor.Suggest.look;
import static dev.mce.editor.Suggest.owner;
import static dev.mce.editor.Suggest.text;

import com.google.gson.JsonObject;
import dev.mce.data.expr.Expr;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.Enums;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/** Lines where only some words are possible (D20): the words, parted by spaces. */
final class Closed {
    private Closed() {}

    /** Empty when it is not such a line. */
    static String of(DocTree tree, DocTree.Row r) {
        if (r.key() == null) return "";
        JsonObject owner = owner(r);
        String world = r.path().equals(r.key()) ? WorldPieces.closed(tree, r.key()) : "";
        if (!world.isEmpty()) return world;
        String role = RolePieces.closed(tree, r.key());
        if (role.isEmpty()) role = FolkPieces.closed(tree, r);
        if (!role.isEmpty()) return role;
        return switch (r.key()) {
            case "action" -> owner.has("quest") ? "start advance complete fail" : "";
            case "op" ->
                owner.has("args")
                        ? text(owner, "op").matches("[-+*/]") ? "+ - * /" : "== != >= > <= <"
                        : text(owner, "type").equals("set") ? "= += -= toggle" : "== != > >= < <=";
            case "breaks" -> "up fall blast";
            case "after" -> owner.has("blocks") ? "back lands gone" : "";
            case "late" -> "on again lost";
            case "as" -> look(r) ? "light wall carved world band" : "";
            case "style" -> comic(r) ? "night ink noir paper plain" : "";
            case "size" -> r.path().contains("panels[") ? "small wide row page" : "";
            case "scope" -> tree.kind.equals("variables") ? "player world global quest" : "player world";
            case "type" -> tree.kind.equals("variables") ? "bool int float string enum" : "";
            case "nameplate" -> "always near never";
            case "repeat" -> "once once_per_player cooldown always";
            case "when" -> tree.kind.equals("trigger") ? TriggerPieces.WHEN : "";
            case "kind" ->
                glass(owner)
                        ? "mirror window"
                        : r.path().contains("moves[")
                                ? "strike spin leap charge wave rain call"
                                : r.path().contains("panels[")
                                        ? "say think shout box boom"
                                        : text(owner, "type").equals("chase")
                                                ? "collapse fire dark nothing"
                                                : text(owner, "type").equals("disaster")
                                                        ? "storm quake meteors fog ash blizzard sand eclipse"
                                                        : r.path().contains("visions[")
                                                                ? "whisper eyes steps knock figure behind shadow hands flicker name breath own"
                                                                : r.path().matches(".*(cures|harms)\\[.*")
                                                                                || text(owner, "type")
                                                                                        .equals("wounds")
                                                                        ? "cut broken burn"
                                                                        : text(owner, "type")
                                                                                        .equals("dream")
                                                                                ? "dream memory nightmare"
                                                                                : "";
            case "by" -> FarPieces.by(r.path(), text(owner, "type"));
            case "sign" -> String.join(" ", dev.mce.data.model.Stars.NAMES);
            case "shows" ->
                text(owner, "type").equals("lens") ? "night spirits living" : "same nobody other late still back";
            case "roll" -> "night leather cloth";
            case "holds" -> text(owner, "type").equals("loose") ? "falls rope door wheel floats" : "";
            case "body" -> "camcorder spirit scanner none";
            case "glass" -> "clean old cracked";
            case "border" -> "carved plain none";
            case "turns" -> text(owner, "type").equals("dolls") ? "head body not" : "";
            case "does" ->
                glass(owner) ? "nothing writes reaches breaks"
                        : text(owner, "type").equals("haunt") ? "doors chests pictures things lamps knocks steps whispers" :
                tree.kind.equals("trigger") && r.path().equals("does")
                        ? TriggerPieces.DOES
                        : r.path().endsWith(".goal.does") ? GOALS
                        : r.path().contains("deeds[") ? GrowPieces.DOES : "nothing shut open move turn swap";
            case "weak" -> "nothing contact wind";
            case "lamp" -> "dark always";
            case "gender" -> "male female";
            case "doors" -> "usual all none";
            case "bust" -> "none small medium large";
            case "side" -> tree.kind.equals("panel") ? "top_left top top_right left middle right bottom_left bottom bottom_right" : r.path().startsWith("rest.") ? "back right left front table" : "front back left right top bottom";
            case "view" -> "face shoulder both wide me eyes";
            case "presentation" -> "screen hud";
            case "hands" -> "quiet calm lively";
            case "letters" -> r.path().equals("settings.letters") ? "soft none" : "";
            case "meanwhile" -> r.path().equals("settings.meanwhile") ? "own stay follow" : "";
            case "away" -> r.path().equals("settings.away") ? "wait go_on end" : "";
            case "act" ->
                CuePieces.ALL.stream().map(Piece::name).filter(n -> !n.matches("until|wear")).collect(Collectors.joining(" "));
            case "mode" -> text(owner, "action").equals("control") ? "choose hold mash" : "global per_player live";
            case "open" -> text(owner, "type").equals("heroes") ? "once always never" : "";
            case "be" -> owner.has("role") ? "open lock hide usual points learn forget play" : "open lock hide usual go";
            case "state" -> tree.kind.equals("realm") ? "open locked hidden" : "";
            case "how" ->
                JourneyPieces.how(r, text(owner, "type")) != null
                        ? JourneyPieces.how(r, text(owner, "type"))
                        : r.path().matches(".*(steps|day|acts)\\[.*")
                        ? "auto go player sit lie open light out use work take put look"
                        : text(owner, "type").equals("build")
                                ? "rise fall spread random once unseen"
                                : text(owner, "type").equals("lights")
                                        ? "flicker once towards random"
                                        : "hand support carry back hug shake give take apart";
            case "to", "moves", "trace", "signs" -> ReactPieces.closed(r);
            case "tie" -> r.path().endsWith(".vote.tie") ? "random first asked" : "";
            case "often" -> "once day always";
            case "mood" -> "neutral happy sad angry afraid surprised sly tired asking lively tearful crying touched embarrassed nervous horrified exhausted";
            case "key" -> tree.kind.equals("scene") ? CONTROL_KEYS : tree.kind.equals("panel") ? PanelPieces.KEYS : "";
            case "of" -> tree.kind.equals("trigger") && text(owner, "when").equals("key") ? PanelPieces.KEYS : "";
            case "tone" -> text(owner, "type").equals("tape") ? "grey green color" : text(owner, "type").equals("outdoors") ? "film warm cold rich soft dark old game" : "";
            case "look" -> tree.kind.equals("panel") && r.path().startsWith("parts[") ? dev.mce.data.model.PanelDef.LOOKS : looks(tree, r, text(owner, "type"));
            case "shape" ->
                text(owner, "type").equals("handlight")
                        ? "beam round"
                        : text(owner, "type").equals("rune")
                                ? "circle triangle square star spiral bolt wave infinity"
                                : Arrays.stream(EffectDef.Shape.values())
                                        .map(l -> l.id)
                                        .collect(Collectors.joining(" "));
            case "from" ->
                text(owner, "type").equals("map")
                        ? "anywhere places never"
                        : tree.kind.equals("effect") ? "ball box ring" : "";
            case "hurt", "heal" -> BODY;
            case "wounds", "bag", "hunger", "focus", "map", "growth", "fragments", "sky", "belt", "trade", "stall", "pause", "tasks" -> PartPieces.rule(tree.kind, r.key());
            case "figure", "where" ->
                !text(owner, "type").equals("growth") ? "" : r.key().equals("figure") ? "facing away" : "place fire story";
            case "way" -> tree.kind.equals("panel") ? "right left up down" : r.path().contains("cures[") ? "hold wind turn rub stitch drink" : "";
            case "part" -> owner.has("fn") || r.path().matches(".*(cures|harms)\\[.*") ? BODY : "all upper lower face";
            case "hand" -> "right left both";
            case "at" ->
                text(owner, "type").equals("screen_text") ? "middle higher lower top bottom top_left top_right bottom_left bottom_right" :
                "right_hand left_hand right_shoulder left_shoulder right_cheek left_cheek head chest back waist";
            case "perspective" -> "first third";
            case "others" -> "ghost hide nobody show";
            case "category" -> "music ambient voice sfx";
            case "align" -> tree.kind.equals("scene") || text(owner, "type").equals("screen_text") ? "left middle right" : "";
            case "comes" -> tree.kind.equals("scene") || text(owner, "type").equals("screen_text") ? "fade letters rise grow" : "";
            case "ease" -> "linear step easeIn easeOut easeInOut smooth";
            case "is" -> text(owner, "fn").equals("npc_does") ? Expr.Who.WORDS : Expr.Now.WORDS.getOrDefault(text(owner, "fn"), "");
            case "weather" -> "clear rain thunder";
            default -> "";
        };
    }

    /** A line of a key of the sky, or of another land in it. */
    static boolean heaven(DocTree tree, DocTree.Row r, String type) {
        if (!tree.kind.equals("scene") || !r.path().matches("tracks\\[\\d+]\\.keys\\[.*")) return false;
        int t = Integer.parseInt(r.path().substring(7, r.path().indexOf(']')));
        return text(SceneKeys.track(tree.doc, t), "type").equals(type);
    }

    private static String looks(DocTree tree, DocTree.Row r, String type) {
        if (tree.kind.equals("note")) return "paper stone screen";
        if (heaven(tree, r, "sky"))
            return Arrays.stream(dev.mce.data.model.SkyLook.values()).map(l -> l.id).collect(Collectors.joining(" "));
        if (r.path().contains("packs[")) return "cloth leather hunter traveller";
        String own = FormValues.looks(type);
        if (own != null) return own;
        return device(r).isEmpty()
                ? Arrays.stream(Enums.Look.values()).map(l -> l.id).collect(Collectors.joining(" "))
                : LOOKS.getOrDefault(device(r), "");
    }

    /** The usual one first; resource packs may bring others ({@link DeviceScreen}). */
    private static final Map<String, String> LOOKS =
            Map.of("radio", "field handset cabinet", "phone", "slate glass flip", "mirror", "moth hand shard");

    /** Radio, phone or mirror when the line belongs to one. */
    static String device(DocTree.Row r) {
        JsonObject o = owner(r);
        if (!text(o, "type").matches("device|call")) return "";
        return o.has("by") ? text(o, "by") : text(o, "type").equals("call") ? "phone" : "radio";
    }

    private static boolean glass(JsonObject owner) {
        return text(owner, "type").equals("glass");
    }

    /** What a large event counts: the usual things first. */
    private static final String GOALS = TriggerPieces.DOES + " signal";

    private static final String BODY = "head body arm_right arm_left leg_right leg_left limbs all";

    private static final String CONTROL_KEYS =
            "forward back left right jump sneak sprint use attack drop inventory swap 1 2 3 4";
}
