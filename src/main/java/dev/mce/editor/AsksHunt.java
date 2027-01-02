package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Body;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Somebody looks for the player: who, where they go, how well they see and hear, how long it lasts (D269). */
final class AsksHunt extends Asks {
    private static final int SEES = 0xFFFFD966, HEARS = 0xFF7FB4FF, WAY = 0xFF59CCFF;

    AsksHunt(AskScreen on) {
        super(on);
        who();
        ask("round", Icon.WALK, TEAL)
                .says(() -> way("path").isEmpty() ? say("round.free") : say("round.points", way("path").size()))
                .focus(() -> over(way("path"), body()))
                .marks(() -> points("path", 0, WAY))
                .lines(l -> l.way(way("path"), 0, WAY))
                .puts(a -> point("path", a.at()))
                .card(c -> {
                    c.line(say("round.about"));
                    walked(c, "path");
                    if (o().has("path")) c.button(Icon.CROSS, say("round.none"), () -> {
                        remember();
                        o().remove("path");
                        on.changed();
                    });
                });
        ask("senses", Icon.EYE, GOLD)
                .says(() -> say("senses.has", n(num("sees", 14)), n(num("hears", 8))) + "\n" + say(is("looks", true) ? "looks.yes" : "looks.no"))
                .focus(this::around)
                .lines(l -> {
                    Vec3 at = around().at();
                    if (at == null) return;
                    l.ring(at, num("sees", 14), SEES);
                    l.ring(at, num("hears", 8), HEARS);
                })
                .card(c -> {
                    slide(c, say("sees"), "sees", 14, 2, 40, 1, AsksHunt::n);
                    slide(c, say("hears"), "hears", 8, 0, 30, 1, AsksHunt::n);
                    slide(c, say("speed"), "speed", 1, 0.4, 2, 0.1, AsksHunt::n);
                    c.button(is("looks", true) ? Icon.SEARCH : Icon.CROSS, say(is("looks", true) ? "looks.yes" : "looks.no"), () -> turn("looks", true));
                });
        ask("long", Icon.WAIT, GREEN).says(this::lasts).focus(this::around).card(c -> {
            slide(c, say("lasts"), "seconds", 0, 0, 300, 5, v -> v == 0 ? say("endless") : say("sec", n(v)));
            c.line(say(num("seconds", 0) == 0 ? "lasts.story" : "lasts.then"));
        });
        ends("caught", "caught", Icon.LOOP, VIOLET);
        ends("hidden", "then", Icon.STAR, BLUE);
    }

    private String lasts() {
        return num("seconds", 0) == 0 ? say("endless") : say("sec", n(num("seconds", 0)));
    }

    private List<Body> body() {
        List<Vec3> way = way("path");
        if (text("npc", "").isEmpty()) return List.of();
        return way.isEmpty() ? person(text("npc", ""), 0, "").bodies() : List.of(new Body(text("npc", ""), way.get(0), facing(way.get(0)), "mce:look_around"));
    }

    private Focus around() {
        List<Body> who = body();
        if (who.isEmpty()) return Focus.HERE;
        Vec3 at = who.get(0).feet();
        return new Focus(at, around(at, Math.min(16, num("sees", 14))), -1, who);
    }
}
