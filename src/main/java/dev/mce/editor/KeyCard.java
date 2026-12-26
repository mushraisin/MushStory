package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/** A card in the right column of a scene about keys of one kind (D186): the few things that matter, the rest on demand. */
abstract class KeyCard {
    final TimelineScreen s;
    final Card card = new Card();
    /** All fields of the key are wanted under the card. */
    boolean more;

    private final String words;

    KeyCard(TimelineScreen s, String words) {
        this.s = s;
        this.words = "mce.editor.cut." + words + ".";
    }

    final String t(String key, Object... with) {
        return I18n.get(words + key, with);
    }

    final JsonObject doc() {
        return s.tree.doc;
    }

    /** A line pulled between {@code least} and {@code most}; {@code fine} numbers for one whole. */
    final void slider(JsonObject now, String field, double usual, double least, double most, double fine, Consumer<Consumer<JsonObject>> change) {
        double v = now.has(field) ? now.get(field).getAsDouble() : usual;
        String said = fine >= 10 ? String.valueOf(Math.round(v * 100)) : Card.number(v);
        card.slider(t(field), said, (v - least) / (most - least), p -> change.accept(k -> put(k, field, Math.round((least + p * (most - least)) * fine) / fine, usual)));
    }

    /** What is as usual is not written down. */
    static void put(JsonObject key, String field, double v, double usual) {
        if (Math.abs(v - usual) < 1e-6) key.remove(field);
        else if (v == Math.rint(v)) key.addProperty(field, (int) v);
        else key.addProperty(field, Math.round(v * 1000) / 1000.0);
    }

    final void rest() {
        card.button(more ? Icon.OPEN : Icon.CLOSED, I18n.get("mce.editor.cut.card.more"), () -> more = !more);
        card.end();
    }
}
