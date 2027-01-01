package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** What holds in a whole world (D254): the same fields for one world and for all worlds of a story. */
final class WorldPieces {
    /** One card each in the studio of a world. */
    static final String DIES = "death spawn beds keeps xp revived", VOID = "abyss below hurt", MAY = "builds monsters pvp fall starve mode";

    static final List<Piece> ALL = List.of(
            p("comes", "world_comes", "'last'"),
            p("death", "world_death", "'here'"),
            p("spawn", "world_spawn", "'@anchor'"),
            p("beds", "world_beds", "false"),
            p("keeps", "world_keeps", "'all'"),
            p("xp", "world_xp", "true"),
            p("revived", "world_revived", "[{'type':'message','text':'@text'}]"),
            p("abyss", "world_abyss", "'back'"),
            p("below", "world_below", "0"),
            p("hurt", "world_hurt", "4"),
            p("builds", "world_builds", "false"),
            p("monsters", "world_monsters", "false"),
            p("pvp", "world_pvp", "false"),
            p("fall", "world_fall", "false"),
            p("starve", "world_starve", "false"),
            p("mode", "world_mode", "'adventure'"));

    private WorldPieces() {}

    /** The words to choose from, or nothing when the field is another one. */
    static String closed(DocTree tree, String key) {
        if (!tree.kind.matches("realm|project")) return "";
        return switch (key) {
            case "comes" -> "spawn last";
            case "death" -> "here game";
            case "keeps" -> "drop all worn lose";
            case "abyss" -> "death spawn back";
            case "mode" -> "survival adventure";
            default -> "";
        };
    }

    /** What a card says: only what is not as usual, or how it is then. */
    static String words(JsonObject d, String fields, String usual) {
        List<String> out = new ArrayList<>();
        for (String k : fields.split(" ")) {
            if (!d.has(k) || !d.get(k).isJsonPrimitive() || k.matches("spawn|below")) continue;
            var v = d.getAsJsonPrimitive(k);
            String key = "mce.editor.world." + k + "." + v.getAsString();
            if (v.isNumber()) out.add(I18n.get("mce.editor.world." + k, FormValues.number(v.getAsDouble())));
            else if (I18n.exists(key)) out.add(I18n.get(key));
        }
        return out.isEmpty() ? I18n.get(usual) : Plan.big(String.join(", ", out));
    }
}
