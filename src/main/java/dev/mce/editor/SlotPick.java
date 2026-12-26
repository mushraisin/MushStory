package dev.mce.editor;

import dev.mce.data.expr.Slots;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** Names and numbers the author puts into a text, see {@link Slots} (D179). */
final class SlotPick {
    private SlotPick() {}

    /** The values are what is written: {@code {player}}. */
    static List<Suggest.Option> of(Suggest.Known known, String ns) {
        List<Suggest.Option> out = new ArrayList<>();
        for (String own : List.of("player", "fragments", "time", "day"))
            out.add(new Suggest.Option("{" + own + "}", I18n.get("mce.editor.slot." + own)));
        out.add(new Suggest.Option(
                "{fragments|" + I18n.get("mce.editor.slot.forms") + "}", I18n.get("mce.editor.slot.fragments_word")));
        List<Suggest.Option> kept = new ArrayList<>(known.of("variable"));
        kept.sort(java.util.Comparator.comparing(v -> !v.value().startsWith(ns + ":"))); // of this story first
        for (Suggest.Option v : kept) {
            boolean mine = v.value().startsWith(ns + ":");
            String id = mine ? v.value().substring(ns.length() + 1) : v.value();
            if (v.label().equals("bool")) // the type stands beside the name
                out.add(new Suggest.Option(
                        "{" + id + "|" + I18n.get("mce.editor.slot.yes") + "|" + I18n.get("mce.editor.slot.no") + "}",
                        I18n.get("mce.editor.slot.flag", id)));
            else out.add(new Suggest.Option("{" + id + "}", I18n.get("mce.editor.slot.value", id)));
        }
        return out;
    }
}
