package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.ScreenText;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/** Free words on the screen of a scene: how large they are, their colour, how they come and go. */
final class TextCard extends KeyCard {
    TextCard(TimelineScreen s) {
        super(s, "text");
    }

    void layout(int left, int top, JsonObject key) {
        if (key == null) {
            card.none();
            return;
        }
        card.begin(left, top, t("title"), Icon.TEXT);
        card.keep(s.keys::copy, s.keys::delete, () -> s.history.remember(s.tree));
        ready(key, "name", Icon.GROW, 4, 2, 0.5, 0.5, "middle");
        ready(key, "line", Icon.TEXT, 2, 0, 0.5, 0.5, "middle");
        ready(key, "corner", Icon.MARK, 1.5, 0, 0.06, 0.85, "left");
        if (more) { // all of it is in the fields below
            rest();
            return;
        }
        double size = TextHand.size(key), span = Math.log(ScreenText.MOST / ScreenText.LEAST);
        card.slider(t("size"), Card.number(size), Math.log(size / ScreenText.LEAST) / span, p -> pull(k -> TextHand.size(k, ScreenText.LEAST * Math.exp(p * span))));
        String color = key.has("color") ? key.get("color").getAsString() : "#ffffff";
        card.choice(t("color"), color(color), () -> pick(Suggest.colors(), "color", "#ffffff"));
        pick(key, "comes", "fade", List.of("fade", "letters", "rise", "grow"));
        time(key, "fadeIn", 60);
        time(key, "fadeOut", 60);
        rest();
    }

    private static String color(String of) {
        for (Suggest.Option o : Suggest.colors()) if (o.value().equalsIgnoreCase(of)) return o.label();
        return of;
    }

    /** A place and a size that often fit; the words and the colour stay. */
    private void ready(JsonObject key, String name, Icon icon, double size, double gap, double x, double y, String align) {
        boolean on = TextHand.size(key) == size && TextHand.place(key, 0) == x && TextHand.place(key, 1) == y;
        card.tile(icon, t("ready." + name), on, () -> now(k -> {
            TextHand.size(k, size);
            put(k, "gap", gap, 0);
            TextHand.put(k, x, y);
            word(k, "align", align, "middle");
        }));
    }

    private void pick(JsonObject key, String field, String usual, List<String> all) {
        String now = key.has(field) ? key.get(field).getAsString() : usual;
        card.choice(t(field), EditorText.value(field, now), () -> pick(all.stream().map(v -> new Suggest.Option(v, EditorText.value(field, v))).toList(), field, usual));
    }

    private void pick(List<Suggest.Option> all, String field, String usual) {
        s.box.open(all, o -> now(k -> word(k, field, o.value(), usual)));
    }

    private static void word(JsonObject key, String field, String v, String usual) {
        if (v.equals(usual)) key.remove(field);
        else key.addProperty(field, v);
    }

    private void time(JsonObject key, String field, int most) {
        int now = key.has(field) ? key.get(field).getAsInt() : ScreenText.SOON;
        card.slider(t(field), I18n.get("mce.editor.cut.text.seconds", Card.number(now / 20.0)), now / (double) most, p -> pull(k -> put(k, field, Math.round(p * most), ScreenText.SOON)));
    }

    /** All at once. */
    private void now(Consumer<JsonObject> how) {
        JsonObject k = s.selected();
        if (k == null) return;
        s.history.remember(s.tree);
        how.accept(k);
        s.edited();
    }

    /** While a slider is held; the card has remembered how it was. */
    private void pull(Consumer<JsonObject> how) {
        if (s.selected() == null) return;
        how.accept(s.selected());
        s.changed();
    }
}
