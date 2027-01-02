package dev.mce.editor;

import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;

/** Nothing weighs (D282): a place or the player alone, how high it reaches and how fast it bears up. */
final class AsksFloat extends AsksPower {
    AsksFloat(AskScreen on) {
        super(on);
        ask("float.at", Icon.FIELD, GOLD)
                .says(() -> is("self", false) ? say("float.self") : say("power.radius") + ": " + n(num("radius", 12)) + "\n" + say("float.high") + ": " + n(num("high", 14)))
                .focus(this::all)
                .lines(this::edge)
                .marks(() -> is("self", false) ? java.util.List.of() : mark())
                .puts(a -> {
                    if (!is("self", false)) put("at", local(a.at()));
                })
                .card(c -> {
                    c.tile(Icon.FIELD, say("float.place"), !is("self", false), () -> put("self", new JsonPrimitive(false)));
                    c.tile(Icon.NPC, say("float.self"), is("self", false), () -> put("self", new JsonPrimitive(true)));
                    if (is("self", false)) {
                        c.line(say("float.self.about"));
                        return;
                    }
                    slide(c, say("power.radius"), "radius", 12, 2, 96, 1, v -> n(v));
                    slide(c, say("float.high"), "high", 14, 2, 128, 1, v -> n(v));
                });
        ask("float.how", Icon.UP, VIOLET)
                .says(() -> say("float.rise") + ": " + n(num("rise", 0.8)) + "\n" + say(is("crumbs", true) ? "float.crumbs" : "float.clean"))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    slide(c, say("float.rise"), "rise", 0.8, 0, 8, 0.1, v -> v == 0 ? say("float.hangs") : say("float.speed", n(v)));
                    c.button(is("crumbs", true) ? Icon.CHECK : Icon.CROSS, say("float.crumbs"), () -> turn("crumbs", true));
                    c.line(say("float.about"));
                });
        time("weightless_off");
        ends("float.entered", "entered", Icon.LEAD, TEAL).focus(this::all);
        ends("power.then", "then", Icon.STAR, GREEN).focus(this::all);
    }

    @Override
    Focus all() {
        return round(16, num("radius", 12));
    }

    @Override
    void edge(SpotLines l) {
        if (!is("self", false)) l.ring(middle(), num("radius", 12), EDGE);
    }
}
