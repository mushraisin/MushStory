package dev.mce.editor;

import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import java.util.List;

/** Riddles with a window of their own: a lock, a melody, a sign (D269). */
final class AsksRiddle extends Asks {
    /** More letters than this are not entered with rings. */
    private static final int LONG = 12;

    AsksRiddle(AskScreen on, String type) {
        super(on);
        switch (type) {
            case "lock" -> lock();
            case "code" -> code();
            case "melody" -> ask("melody", Icon.SOUND, TEAL)
                    .says(() -> text("notes"))
                    .fields("notes", "sound")
                    .card(c -> {
                        c.line(say("melody.about"));
                        slide(c, say("melody.pace"), "pace", 9, 3, 30, 1, v -> say("sec", n(v / 20)));
                        tries(c);
                    });
            default -> ask("rune", Icon.PENCIL, TEAL)
                    .says(() -> o().has("drawing") ? say("rune.own") : say("shape." + text("shape", "circle")))
                    .fields("drawing")
                    .card(c -> {
                        kinds(c, "shape", "circle", "circle:LOOP", "triangle:UP", "square:FIELD", "star:STAR", "spiral:TURN", "bolt:EFFECT", "wave:WAVE", "infinity:LINK");
                        boolean hint = is("hint", true);
                        c.button(hint ? Icon.EYE : Icon.CROSS, say(hint ? "rune.hint" : "rune.blind"), () -> put("hint", new JsonPrimitive(!hint)));
                        tries(c);
                    });
        }
        boolean code = type.equals("code");
        ends("solved", code ? "right" : "solved", Icon.STAR, BLUE);
        ends("lost", code ? "wrong" : "lost", Icon.LOOP, VIOLET);
    }

    private void code() {
        ask("code", Icon.LOCK, TEAL)
                .says(() -> text("answer", "...") + "\n" + say("code." + with()))
                .fields("text", "answer")
                .card(c -> {
                    for (String k : List.of("rings:LOCK", "typewriter:PENCIL", "abacus:AXES")) {
                        String[] of = k.split(":");
                        c.tile(Icon.valueOf(of[1]), say("code." + of[0]), with().equals(of[0]), () -> put("look", of[0]));
                    }
                    if (with().equals("abacus") && !text("answer", "").matches("\\d{0,6}")) c.line(say("code.digits"));
                    tries(c);
                });
    }

    /** What it is entered with; long words come on a typewriter by themselves. */
    private String with() {
        return text("look", text("answer", "").length() > LONG ? "typewriter" : "rings");
    }

    private void tries(Card c) {
        slide(c, say("tries"), "tries", 0, 0, 10, 1, v -> v == 0 ? say("endless") : n(v));
    }

    private String text(String list) {
        return o().has(list) ? o().get(list).toString().replaceAll("[\\[\\]]", "").replace(",", " ") : "";
    }

    private void lock() {
        ask("level", Icon.LOCK, TEAL)
                .says(() -> say("level." + (int) num("level", 2)) + "\n" + say("picks") + ": " + n(num("picks", 3)))
                .card(c -> {
                    for (int i = 1; i <= 5; i++) {
                        int n = i;
                        c.tile(i < 3 ? Icon.EASE : i < 5 ? Icon.LOCK : Icon.ALERT, say("level." + i), num("level", 2) == i, () -> put("level", new JsonPrimitive(n)));
                    }
                    slide(c, say("picks"), "picks", 3, 1, 12, 1, AsksRiddle::n);
                    pick(c, say("picks.item"), "item", "item");
                    c.line(say("picks.about"));
                });
    }
}
