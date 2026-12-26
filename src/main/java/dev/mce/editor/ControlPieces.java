package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;

/** Ready keys about control, time and the picture of a scene (D27); same notation as {@link Pieces}. */
final class ControlPieces {
    private ControlPieces() {}

    static final List<Piece> KEYS = List.of(
            p(
                    "control_hold",
                    "{'t':0,'action':'control','mode':'hold','ticks':60,'keys':[{'key':'forward','text':'@text'}]}"),
            p(
                    "control_mash",
                    "{'t':0,'action':'control','mode':'mash','ticks':40,'presses':8,'slip':0.3,'keys':[{'key':'jump','text':'@text'}]}"),
            p("control_react", "{'t':0,'action':'control','time':30,'keys':[{'key':'sneak','text':'@text'}]}"),
            p(
                    "control_choose",
                    "{'t':0,'action':'control','text':'@text','keys':[{'key':'use','text':'@text'},{'key':'back','text':'@text'}]}"),
            PropPieces.CHOICE,
            p("look", "{'t':0,'action':'look','ticks':80,'yaw':60,'pitch':35}"),
            p("jump_to", "{'t':0,'action':'jump','to':'@checkpoint'}"),
            p("slow", "{'t':0,'action':'speed','speed':0.3,'ticks':20}"),
            p("filter", "{'t':0,'action':'filter','look':'sepia','ticks':60}"),
            p("blur", "{'t':0,'action':'blur','ticks':60}"));

    static final List<Piece> INPUTS =
            List.of(p("key_more", "{'key':'use','text':'@text'}"), p("key_back", "{'key':'back','back':true}"));

    private static final Piece BLEND = p("blend", "10");

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "input",
                    Piece.join(
                            List.of(
                                    p("text", "'@text'"),
                                    p("back", "true"),
                                    p("then", "{'go':'@checkpoint'}"),
                                    p("hover", "[{'who':'player','to':'@prop'}]"),
                                    p("spot", "[1,1,0]")),
                            ConditionPieces.of("require")),
            "outcome",
                    List.of(
                            p("go", "'@checkpoint'"),
                            p("do", "[{'type':'set','var':'@variable','value':true}]"),
                            p("scene", "'@scene'")),
            "vote",
                    List.of(p("time", "400"), p("tie", "'random'"), p("reach", "vote_reach", "48")),
            "key:control",
                    List.of(
                            p("text", "'@text'"),
                            p("time", "60"),
                            p("cursor", "true"),
                            p("vote", "{'time':400,'tie':'random'}"),
                            p("ticks", "40"),
                            p("speed", "0.3"),
                            p("then", "{'go':'@checkpoint'}"),
                            p("else", "{'go':'@checkpoint'}"),
                            p("presses", "8"),
                            p("slip", "0.3")),
            "key:jump", List.of(p("when", "{'fn':'flag','id':'@variable'}")),
            "key:speed", List.of(BLEND),
            "key:filter", List.of(p("power", "0.7"), p("to", "power_to", "1.0"), p("color", "'#7aa0ff'"), BLEND),
            "key:blur", List.of(p("on", "'player'"), p("power", "0.6"), BLEND));

    /** A control has fields for several kinds of it; the others only confuse. */
    static boolean fits(JsonObject key, String name) {
        if (is(key, "type", "filter") || is(key, "action", "filter")) {
            if (!key.has("look")) return name.equals("look") || name.equals("blend"); // back to the usual
            return !name.equals("color") || is(key, "look", "tint");
        }
        if (!is(key, "action", "control")) return true;
        String mode = key.has("mode") ? key.get("mode").getAsString() : "choose";
        return switch (name) {
            case "time", "cursor", "vote" -> mode.equals("choose");
            case "speed" -> mode.equals("hold");
            case "presses", "slip" -> mode.equals("mash");
            case "ticks" -> !mode.equals("choose");
            default -> true;
        };
    }

    private static boolean is(JsonObject o, String field, String value) {
        return o.has(field)
                && o.get(field).isJsonPrimitive()
                && o.get(field).getAsString().equals(value);
    }
}
