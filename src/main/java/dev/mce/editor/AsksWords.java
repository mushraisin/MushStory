package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.ScreenText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** Free words on the screen outside of cutscenes: written, pulled to their place, and seen as they come (D271). */
final class AsksWords extends Asks {
    AsksWords(AskScreen on) {
        super(on);
        hand = new WordsHand(on, this::o);
        ask("words", Icon.TEXT, BLUE).says(this::written).fields("text").card(c -> {
            ready(c, "name", Icon.GROW, 4, 2, 0.5, 0.5, "middle");
            ready(c, "line", Icon.TEXT, 2, 0, 0.5, 0.5, "middle");
            ready(c, "corner", Icon.MARK, 1.5, 0, 0.06, 0.85, "left");
        });
        ask("look", Icon.EASE, VIOLET)
                .says(() -> I18n.get("mce.editor.cut.text.size") + ": " + Card.number(TextHand.size(o())) + "\n" + color())
                .card(c -> {
                    double size = TextHand.size(o()), span = Math.log(ScreenText.MOST / ScreenText.LEAST);
                    c.slider(cut("size"), Card.number(size), Math.log(size / ScreenText.LEAST) / span, p -> {
                        TextHand.size(o(), ScreenText.LEAST * Math.exp(p * span));
                        tree.dirty = true;
                        on.changed();
                    });
                    c.choice(cut("color"), color(), () -> on.pick(row("color")));
                    for (String a : List.of("left", "middle", "right"))
                        c.tile(Icon.FIELD, EditorText.value("align", a), text("align", "middle").equals(a), () -> word("align", a, "middle"));
                    c.button(is("bold", false) ? Icon.CHECK : Icon.CROSS, say("words.bold"), () -> turn("bold", false));
                    c.button(is("shade", true) ? Icon.CHECK : Icon.CROSS, say("words.shade"), () -> turn("shade", true));
                });
        ask("comes", Icon.PLAY, TEAL)
                .says(() -> EditorText.value("comes", text("comes", "fade")) + "\n" + I18n.get("mce.editor.cut.text.seconds", n(num("ticks", 60) / 20)))
                .card(c -> {
                    String[][] all = {{"fade", "EYE"}, {"letters", "PENCIL"}, {"rise", "UP"}, {"grow", "GROW"}};
                    for (String[] a : all)
                        c.tile(Icon.valueOf(a[1]), say("words." + a[0]), text("comes", "fade").equals(a[0]), () -> {
                            word("comes", a[0], "fade");
                            hand.plays();
                        });
                    slide(c, cut("fadeIn"), "fadeIn", ScreenText.SOON, 0, 100, 5, AsksWords::seconds);
                    slide(c, say("words.stays"), "ticks", 60, 20, 400, 10, AsksWords::seconds);
                    slide(c, cut("fadeOut"), "fadeOut", ScreenText.SOON, 0, 100, 5, AsksWords::seconds);
                    c.button(Icon.PLAY, say("words.again"), hand::plays);
                });
    }

    private final WordsHand hand;

    @Override
    WordsHand hand() {
        return hand;
    }

    /** What is said before and after it in the same list. */
    @Override
    List<JsonObject> beside() {
        List<JsonObject> out = new ArrayList<>();
        if (row().parent() instanceof JsonArray a)
            for (JsonElement e : a)
                if (e instanceof JsonObject x && x != o() && Suggest.text(x, "type").equals("screen_text")) out.add(x);
        return out;
    }

    private static String seconds(double ticks) {
        return I18n.get("mce.editor.cut.text.seconds", n(ticks / 20));
    }

    private static String cut(String key) {
        return I18n.get("mce.editor.cut.text." + key);
    }

    private String written() {
        return tree.text.getOrDefault(text("text", ""), text("text", "")).replace("\n", " ");
    }

    private String color() {
        String now = text("color", "#ffffff");
        return Suggest.colors().stream().filter(c -> c.value().equalsIgnoreCase(now)).map(Suggest.Option::label).findFirst().orElse(now);
    }

    private void word(String field, String v, String usual) {
        remember();
        if (v.equals(usual)) o().remove(field);
        else o().add(field, new JsonPrimitive(v));
        on.changed();
    }

    private void ready(Card c, String name, Icon icon, double size, double gap, double x, double y, String align) {
        List<Double> at = WordsHand.look(o()).at();
        boolean now = TextHand.size(o()) == size && at.get(0) == x && at.get(1) == y;
        c.tile(icon, cut("ready." + name), now, () -> {
            remember();
            TextHand.size(o(), size);
            TextHand.put(o(), x, y);
            if (gap == 0) o().remove("gap");
            else o().addProperty("gap", gap);
            word("align", align, "middle");
        });
    }
}
