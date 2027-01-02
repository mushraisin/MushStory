package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Enums.TriggerWhen;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.client.resources.language.I18n;

/** What sets the story going (D42, D132); same notation as {@link Pieces}. */
final class TriggerPieces {
    private TriggerPieces() {}

    static final String WHEN =
            "join enter exit inside look use does has says hour key fact signal"; // as an author thinks of them, not as they were made

    /** The usual ones first; without the moth, which only skills know. */
    static final String DOES = "sleep eat get craft mine build kill "
            + Arrays.stream(Deed.Does.values())
                    .filter(d -> d != Deed.Does.WANDER && d != Deed.Does.SIGNAL && !"sleep eat get craft mine build kill".contains(d.id))
                    .map(d -> d.id)
                    .collect(Collectors.joining(" "));

    static final List<Piece> FIELDS = List.of(
            p("when", "'use'"),
            p("does", "'sleep'"),
            p("of", "'minecraft:bread'"),
            p("count", "3"),
            p("hour", "21"),
            p("prompt", "'@text'"),
            p("repeat", "'always'"),
            p("cooldown", "200"),
            p("shape", "{'sphere':{'center':[0,0,0],'radius':3}}"));

    /** Whether this kind of event always has a place; others may be bound to one. */
    static boolean placed(JsonObject o) {
        String when = o.has("when") ? o.get("when").getAsString() : "enter";
        return Arrays.stream(TriggerWhen.values()).anyMatch(w -> w.id.equals(when) && w.placed());
    }

    /** The document keeps only what the new kind of event needs, so nothing left over stops it. */
    static void fit(DocTree tree) {
        JsonObject o = tree.doc;
        String when = o.has("when") ? o.get("when").getAsString() : "enter";
        TriggerWhen now = Arrays.stream(TriggerWhen.values())
                .filter(w -> w.id.equals(when))
                .findFirst()
                .orElse(TriggerWhen.ENTER);
        if (now.placed()) {
            if (!o.has("shape")) {
                o.add("shape", JsonParser.parseString("{\"sphere\":{\"center\":[0,0,0],\"radius\":3}}"));
                if (!o.has("anchor"))
                    o.addProperty(
                            "anchor", tree.id.substring(tree.ns.length() + 1).replace('/', '_'));
            }
        } else {
            o.remove("shape");
            o.remove("anchor");
        }
        if (now != TriggerWhen.USE) o.remove("prompt");
        if (now != TriggerWhen.DOES) o.remove("does");
        else if (!o.has("does")) o.addProperty("does", "sleep");
        if (now != TriggerWhen.HOUR) o.remove("hour");
        else if (!o.has("hour")) o.addProperty("hour", 21);
        if (now == TriggerWhen.HAS) {
            if (!o.has("of")) o.addProperty("of", "minecraft:diamond");
        } else if (now == TriggerWhen.SAYS) o.addProperty("of", I18n.get("mce.editor.when.says.word"));
        else if (now == TriggerWhen.SIGNAL) o.addProperty("of", "my_signal");
        else if (now == TriggerWhen.KEY) {
            if (!PanelPieces.KEYS.contains(Suggest.text(o, "of")) || Suggest.text(o, "of").isEmpty()) o.addProperty("of", "r");
        } else if (now != TriggerWhen.DOES || of(o).isEmpty()) o.remove("of");
        if (now == TriggerWhen.FACT && !o.has("require"))
            o.add("require", JsonParser.parseString(ConditionPieces.named("if_hour").json()));
        if (now != TriggerWhen.HAS && now != TriggerWhen.DOES) o.remove("count");
    }

    /** What can be written as {@code of}: a creature, a block, an item, or nothing. */
    static String of(JsonObject o) {
        if (o.has("does")) return GrowPieces.of(o.get("does").getAsString());
        return switch (o.has("when") ? o.get("when").getAsString() : "") {
            case "has" -> "item_or_tag";
            case "signal" -> "signal";
            default -> "";
        };
    }
}
