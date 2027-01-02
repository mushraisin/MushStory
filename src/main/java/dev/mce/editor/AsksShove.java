package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import dev.mce.runtime.physics.Bodies;

/** A blow for what has come loose (D289): which things, from where, how hard. */
final class AsksShove extends AsksPower {
    AsksShove(AskScreen on) {
        super(on);
        ask("shove.what", Icon.FIELD, GOLD)
                .says(() -> text("name", "").isEmpty() ? say("shove.all") : text("name", ""))
                .focus(this::all)
                .card(c -> {
                    if (!Bodies.there()) c.line(say("loose.mod"));
                    pick(c, say("shove.name"), "loose", "name");
                    if (o().has("name")) c.button(Icon.CROSS, say("shove.all"), () -> {
                        remember();
                        o().remove("name");
                        on.changed();
                    });
                    c.line(say("shove.what.how"));
                });
        ask("shove.at", Icon.PUSH, RED)
                .says(() -> say(is("pull", false) ? "shove.pull" : "shove.away"))
                .focus(this::all)
                .marks(this::mark)
                .puts(a -> put("at", local(a.at())))
                .card(c -> {
                    c.tile(Icon.GROW, say("shove.away"), !is("pull", false), () -> put("pull", new com.google.gson.JsonPrimitive(false)));
                    c.tile(Icon.SHRINK, say("shove.pull"), is("pull", false), () -> put("pull", new com.google.gson.JsonPrimitive(true)));
                    if (text("name", "").isEmpty()) slide(c, say("power.radius"), "radius", 8, 1, 64, 1, v -> n(v));
                });
        ask("shove.hard", Icon.SHAKE, BLUE)
                .says(() -> say("loose.speed.is", n(num("speed", 10))))
                .focus(this::all)
                .card(c -> {
                    slide(c, say("loose.speed"), "speed", 10, 0.5, 40, 0.5, v -> n(v));
                    slide(c, say("shove.lift"), "lift", 0.3, 0, 1, 0.1, v -> Math.round(v * 100) + "%");
                    c.button(is("puff", true) ? Icon.CHECK : Icon.CROSS, say("shove.puff"), () -> turn("puff", true));
                });
    }

    @Override
    Focus all() {
        return round(32, num("radius", 8));
    }

    /** There is nothing to be shown before something is loose. */
    @Override
    void shows() {}
}
