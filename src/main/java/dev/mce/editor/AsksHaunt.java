package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.Haunt.Deed;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;

/** A place that is not at rest (D284): where, what happens there, how often. */
final class AsksHaunt extends AsksPower {
    private static final String[][] DEEDS = {
        {"doors", "LOCK"}, {"chests", "GIVE"}, {"pictures", "FIELD"}, {"things", "SPARK"}, {"lamps", "ALERT"}, {"knocks", "BREAK"}, {"steps", "WALK"}, {"whispers", "SOUND"}
    };

    AsksHaunt(AskScreen on) {
        super(on);
        ask("haunt.at", Icon.FIELD, GOLD)
                .says(() -> say("power.radius") + ": " + n(num("radius", 10)))
                .focus(this::all)
                .lines(this::edge)
                .marks(this::mark)
                .puts(a -> put("at", local(a.at())))
                .card(c -> {
                    slide(c, say("power.radius"), "radius", 10, 2, 32, 1, v -> n(v));
                    c.line(say("haunt.near"));
                });
        ask("haunt.does", Icon.ALERT, TEAL)
                .says(() -> does().isEmpty() ? say("haunt.all") : String.join(", ", does().stream().map(d -> say("haunt." + d)).toList()))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    for (String[] d : DEEDS) c.tile(Icon.valueOf(d[1]), say("haunt." + d[0]), does().isEmpty() || does().contains(d[0]), () -> turns(d[0]));
                });
        ask("haunt.often", Icon.WAIT, BLUE)
                .says(() -> often(num("every", 12)) + (is("grows", false) ? "\n" + say("haunt.grows") : ""))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    slide(c, say("haunt.every"), "every", 12, 0, 120, 1, AsksHaunt::often);
                    if (num("every", 12) == 0) {
                        c.line(say("haunt.once.how"));
                        return;
                    }
                    c.button(is("grows", false) ? Icon.CHECK : Icon.CROSS, say("haunt.grows"), () -> turn("grows", false));
                    slide(c, say("power.lasts"), "lasts", 0, 0, 300, 5, v -> v == 0 ? say("power.endless") : say("sec", n(v)));
                });
        ask("haunt.things", Icon.GIVE, VIOLET)
                .fields("things")
                .says(() -> num("harm", 0) == 0 ? say("haunt.harmless") : say("haunt.harm") + ": " + n(num("harm", 0)))
                .focus(this::all)
                .card(c -> {
                    slide(c, say("haunt.harm"), "harm", 0, 0, 10, 1, v -> v == 0 ? say("nothing") : n(v));
                    c.line(say("haunt.things.how"));
                });
        ends("power.then", "then", Icon.STAR, GREEN).focus(this::all);
    }

    static String often(double v) {
        return v == 0 ? say("haunt.once") : say("haunt.each", n(v));
    }

    private List<String> does() {
        List<String> out = new ArrayList<>();
        if (o().get("does") instanceof JsonArray a) for (JsonElement e : a) out.add(e.getAsString());
        return out;
    }

    /** Nothing written means all of it, so the first click leaves one out. */
    private void turns(String deed) {
        List<String> now = does();
        if (now.isEmpty()) for (Deed d : Deed.values()) now.add(d.id);
        if (!now.remove(deed)) now.add(deed);
        if (now.isEmpty()) return;
        JsonArray a = new JsonArray();
        now.forEach(a::add);
        if (now.size() < Deed.values().length) {
            put("does", a);
            return;
        }
        remember();
        o().remove("does");
        on.changed();
    }

    @Override
    Focus all() {
        return round(12, num("radius", 10));
    }

    @Override
    void edge(SpotLines l) {
        l.ring(middle(), num("radius", 10), EDGE);
    }
}
