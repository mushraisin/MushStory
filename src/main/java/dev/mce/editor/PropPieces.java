package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;

/** Things in scenes and the choice with a cursor (D35, D36); same notation as {@link Pieces}. */
final class PropPieces {
    private PropPieces() {}

    static final List<Piece> PROPS = List.of(
            p("prop_item", "{'id':'@id','item':'minecraft:iron_sword'}"),
            p("prop_block", "{'id':'@id','block':'minecraft:barrel'}"),
            p("prop_entity", "{'id':'@id','entity':'minecraft:minecart'}"),
            p("prop_blocks", "{'id':'@id','blocks':{'from':[2,0,-1],'to':[4,0,1]}}"),
            p("prop_light", "{'id':'@id','light':{'color':'#ffd9a0','power':1.5,'range':10}}"));

    private static final Piece MOVE = p("prop_move", "{'t':0,'pos':[2,1,0]}");

    static final List<Piece> KEYS = List.of(
            MOVE,
            p("prop_lie", "{'t':0,'block':[2,0,0],'pos':[0,0.03,0],'rot':[-90,0,0]}"),
            p("prop_hand", "{'t':0,'on':'player','at':'right_hand'}"),
            p("prop_on", "{'t':0,'on':'player','pos':[1,0,0]}"),
            p("prop_spin", "{'t':0,'pos':[2,1,0],'rot':[0,360,0],'ease':'linear'}"),
            p("prop_hide", "{'t':0,'pos':[2,1,0],'hidden':true}"));

    static final Piece TRACK = p("prop", "{'type':'prop','target':'@prop','keys':[" + MOVE.json() + "]}");

    /** A question whose answers change what is seen while the cursor is near them. */
    static final Piece CHOICE = p(
            "control_cursor",
            "{'t':0,'action':'control','cursor':true,'text':'@text','keys':[{'key':'1','text':'@text'},{'key':'2','text':'@text'}]}");

    /** What happens along with a body animation. */
    static final List<Piece> EVENTS = List.of(
            p("sound", "{'t':0,'sound':'minecraft:block.bell.use'}"),
            p("shake", "{'t':0,'shake':0.3}"),
            p("effect_on", "{'t':0,'effect':'mce:stardust','at':'right_hand'}"));

    static final List<Piece> HOVER = List.of(
            p("hover_reach", "{'who':'player','to':'@prop'}"),
            p("hover_away", "{'who':'player','to':'@prop','power':-0.5}"),
            p("hover_anim", "{'who':'player','anim':'mce:think'}"),
            p("hover_prop", "{'who':'@prop','move':[0,0.1,0]}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "scene_prop",
            List.of(p("pivot", "[0,0.5,0]"), p("data", "'{}'"), p("light", "{'color':'#ffd9a0'}"), p("breaks", "'blast'"), p("solid", "true"), p("after", "'lands'"), p("target", "struck", "{'hits':3}")),
            "struck",
            List.of(p("hits", "3"), p("wide", "0.8")),
            "key:prop",
            List.of(
                    p("pos", "[2,1,0]"),
                    p("rot", "[0,90,0]"),
                    p("scale", "1.5"),
                    p("ease", "'linear'"),
                    p("smooth", "true"),
                    p("on", "'player'"),
                    p("at", "'right_hand'"),
                    p("block", "[2,0,0]"),
                    p("hidden", "true"),
                    p("power", "1.0"),
                    p("color", "'#ffd9a0'"),
                    p("apart", "1.0")),
            "lean",
            List.of(
                    p("to", "'@prop'"),
                    p("pos", "[0.5,1,0.3]"),
                    p("hand", "'left'"),
                    p("at", "'right_hand'"),
                    p("offset", "[0,0,0]"),
                    p("power", "0.5"),
                    p("anim", "'mce:think'"),
                    p("part", "'upper'"),
                    p("mirror", "true"),
                    p("move", "[0,0.1,0]"),
                    p("rot", "[0,10,0]")));

    /** The first thing of a scene; a scene without things gets one, so its track has something to move. */
    static String first(DocTree tree) {
        if (!tree.doc.has("props")) tree.doc.add("props", new JsonArray());
        JsonArray props = tree.doc.getAsJsonArray("props");
        if (props.isEmpty())
            props.add(JsonParser.parseString(PROPS.get(0).json().replace("@id", "thing_1")));
        JsonObject one = props.get(0).getAsJsonObject();
        return one.get("id").getAsString();
    }
}
