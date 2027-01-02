package dev.mce.editor;

import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;

/** A shield of light (D282): over what, whom it stops, how much it takes. */
final class AsksDome extends AsksPower {
    private static final String[] STOPS = {"monsters", "players", "shots"};

    AsksDome(AskScreen on) {
        super(on);
        ask("dome.at", Icon.FIELD, GOLD)
                .says(() -> say("power.radius") + ": " + n(num("radius", 10)))
                .focus(this::all)
                .lines(this::edge)
                .marks(this::mark)
                .puts(a -> put("at", local(a.at())))
                .card(c -> {
                    slide(c, say("power.radius"), "radius", 10, 2, 64, 1, v -> n(v));
                    tones(c);
                });
        ask("dome.stops", Icon.HOLD, BLUE)
                .says(this::stops)
                .lacks(() -> stops().isEmpty())
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    c.tile(Icon.BACK, say("dome.out"), !is("inward", false), () -> put("inward", new JsonPrimitive(false)));
                    c.tile(Icon.LOCK, say("dome.in"), is("inward", false), () -> put("inward", new JsonPrimitive(true)));
                    for (String s : STOPS) {
                        boolean usual = !s.equals("players");
                        c.button(is(s, usual) ? Icon.CHECK : Icon.CROSS, say("dome." + s), () -> turn(s, usual));
                    }
                });
        ask("dome.strength", Icon.BREAK, RED)
                .says(() -> num("strength", 0) == 0 ? say("dome.never") : say("dome.strength") + ": " + n(num("strength", 0)))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    slide(c, say("dome.strength"), "strength", 0, 0, 600, 10, v -> v == 0 ? say("dome.never") : n(v));
                    if (num("strength", 0) > 0) slide(c, say("dome.heals"), "heals", 0, 0, 50, 1, v -> v == 0 ? say("nothing") : say("dome.back", n(v)));
                    c.line(say("dome.about"));
                });
        time("dome_off");
        ends("dome.broken", "broken", Icon.ALERT, TEAL).lacks(() -> num("strength", 0) == 0 && !list("broken").isEmpty()).focus(this::all);
        ends("power.then", "then", Icon.STAR, GREEN).focus(this::all);
    }

    private String stops() {
        List<String> out = new ArrayList<>();
        for (String s : STOPS) if (is(s, !s.equals("players"))) out.add(say("dome." + s));
        return String.join("\n", out);
    }

    @Override
    Focus all() {
        return round(18, num("radius", 10));
    }

    @Override
    void edge(SpotLines l) {
        l.ring(middle(), num("radius", 10), EDGE);
    }
}
