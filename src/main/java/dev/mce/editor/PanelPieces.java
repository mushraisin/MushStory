package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonObject;
import dev.mce.data.model.PanelDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Panels an author draws on the screen (D236); same notation as {@link Pieces}. */
final class PanelPieces {
    private PanelPieces() {}

    static final List<Piece> ACTIONS =
            List.of(p("panel_on", "{'type':'panel','panel':'@panel'}"), p("panel_off", "{'type':'panel','panel':'@panel','on':false}"));

    static final List<Piece> PARTS = List.of(
            p("p_text", "{'kind':'text','size':[120,12],'text':'@text'}"),
            p("p_bar", "{'kind':'bar','size':[90,8],'of':'health','color':'#c8443c','back':'#2a1518'}"),
            p("p_row", "{'kind':'row','size':[99,9],'of':'health'}"),
            p("p_item", "{'kind':'item','size':[18,18],'item':'minecraft:emerald','of':'items'}"),
            p("p_slot", "{'kind':'slot','size':[20,20],'slot':0}"),
            p("p_button", "{'kind':'button','size':[90,18],'text':'@text','actions':[{'type':'message','text':'@text'}]}"),
            p("p_picture", "{'kind':'picture','size':[32,32],'picture':'minecraft:textures/item/compass_00.png'}"),
            p("p_box", "{'kind':'box','size':[160,90],'look':'window'}"));

    static final List<Piece> HIDES =
            Stream.of(PanelDef.Hides.values()).map(h -> p("hide_" + h.id, "'" + h.id + "'")).toList();

    private static List<Piece> part(Piece... more) {
        List<Piece> out = new ArrayList<>(List.of(more));
        out.add(p("at", "[0,0]"));
        out.add(p("size", "[40,18]"));
        out.add(p("side", "'middle'"));
        out.add(p("look", "'panel'"));
        out.add(p("back", "'#15161c'"));
        out.addAll(Pieces.condition("require"));
        return out;
    }

    private static final Piece TEXT = p("text", "'@text'"),
            OF = p("of", "'health'"),
            MOST = p("most", "20.0"),
            COLOR = p("color", "'#ffd9a0'"),
            WAY = p("way", "'left'"),
            ITEM = p("item", "'minecraft:apple'"),
            PICTURE = p("picture", "'minecraft:textures/item/compass_00.png'"),
            DOES = p("actions", "[{'type':'message','text':'@text'}]");

    static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry("doc:panel", Piece.join(List.of(
                    p("name", "'@text'"),
                    p("window", "panel_window", "true"),
                    p("always", "panel_always", "true"),
                    p("key", "panel_key", "'r'"),
                    p("hides", "panel_hides", "['hotbar']"),
                    p("dim", "0.5")), Pieces.condition("require"))),
            Map.entry("drawn:p_text", part(TEXT, OF, p("most", "p_large", "2.0"), COLOR, DOES)),
            Map.entry("drawn:p_bar", part(OF, MOST, COLOR, WAY, PICTURE)),
            Map.entry("drawn:p_row", part(OF, MOST, WAY, ITEM, PICTURE)),
            Map.entry("drawn:p_item", part(ITEM, OF, TEXT, COLOR, DOES)),
            Map.entry("drawn:p_slot", part(p("slot", "0"), COLOR, PICTURE)),
            Map.entry("drawn:p_button", part(TEXT, OF, ITEM, PICTURE, COLOR, DOES)),
            Map.entry("drawn:p_picture", part(PICTURE, DOES)),
            Map.entry("drawn:p_box", part(p("most", "p_solid", "70.0"), COLOR)));

    /** Keys that are free in the game, and those only a story without the ready mechanics uses. */
    static final String KEYS =
            "inventory r g h j k z x c v b n m u y i o p tab left.alt left.bracket right.bracket comma period f4 f6 f7 f8 f9 f10";

    static final String SOURCES = "health food armor air xp level items chosen purse fear hour day";

    /** The numbers of the player and all variables. */
    static List<Suggest.Option> sources(Suggest.Known known) {
        List<Suggest.Option> out = new ArrayList<>();
        for (String s : SOURCES.split(" ")) out.add(new Suggest.Option(s, EditorText.value("panel_of", s)));
        out.addAll(known.of("variable"));
        return out;
    }

    // --- several parts at once ---

    /** Sets that are ready to be changed: a hotbar, an inventory. */
    static final List<String> READY = List.of("hotbar", "life", "bag", "worn");

    static List<String> ready(String name) {
        return switch (name) {
            case "hotbar" -> IntStream.range(0, 9)
                    .mapToObj(i -> slot(i, "bottom", (i - 4) * 21, -4))
                    .collect(Collectors.toList());
            case "life" -> List.of(
                    "{'kind':'row','side':'bottom','at':[-45,-30],'size':[99,9],'of':'health'}",
                    "{'kind':'row','side':'bottom','at':[55,-30],'size':[79,9],'of':'food','way':'left','item':'minecraft:bread'}",
                    "{'kind':'bar','side':'bottom','at':[0,-26],'size':[189,2],'of':'xp','color':'#7fd67a','back':'#1d2a1c'}");
            case "bag" -> {
                List<String> out = new ArrayList<>();
                out.add("{'kind':'box','at':[0,0],'size':[206,108],'look':'window'}");
                for (int i = 0; i < 27; i++) out.add(slot(9 + i, "middle", (i % 9 - 4) * 21, (i / 9 - 1) * 21 - 12));
                for (int i = 0; i < 9; i++) out.add(slot(i, "middle", (i - 4) * 21, 36));
                yield out;
            }
            default -> IntStream.of(39, 38, 37, 36, 40)
                    .mapToObj(i -> slot(i, "left", 12, (i == 40 ? 2 : 37 - i) * 21))
                    .collect(Collectors.toList());
        };
    }

    /** What of the game a set stands in for. */
    static List<String> insteadOf(String name) {
        return switch (name) {
            case "hotbar" -> List.of("hotbar");
            case "life" -> List.of("health", "food", "xp");
            default -> List.of();
        };
    }

    private static String slot(int n, String side, int x, int y) {
        return "{'kind':'slot','side':'" + side + "','at':[" + x + "," + y + "],'size':[20,20],'slot':" + n + "}";
    }

    static String kind(JsonObject part) {
        return "p_" + (part.has("kind") ? part.get("kind").getAsString() : "box");
    }
}
