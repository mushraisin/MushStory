package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Body;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** The player runs: from what, which way, how fast, what comes after it (D269). */
final class AsksChase extends Asks {
    /** Blocks a second of a player who runs. */
    private static final double RUNS = 5.6;

    private static final int FIRE = 0xFFFF9A50, SIDE = 0xFF8A5A3A;

    AsksChase(AskScreen on) {
        super(on);
        ask("behind", Icon.ALERT, RED)
                .says(() -> say("kind." + text("kind", "collapse")) + (o().has("npc") ? "\n" + called("npc", "npc") : ""))
                .who(() -> text("npc", ""))
                .lacks(() -> text("kind", "collapse").equals("nothing") && !o().has("npc"))
                .focus(() -> o().has("npc") ? person(text("npc", ""), 0, "") : over(way("path"), List.of()))
                .lines(this::drawn)
                .card(c -> {
                    kinds(c, "kind", "collapse", "collapse:BREAK", "fire:EFFECT", "dark:SKY", "nothing:CROSS");
                    pick(c, say("runs_after"), "npc", "npc");
                    if (o().has("npc")) c.button(Icon.CROSS, say("nobody"), () -> {
                        remember();
                        o().remove("npc");
                        on.changed();
                    });
                });
        ask("path", Icon.WALK, TEAL)
                .says(this::far)
                .lacks(() -> way("path").size() < 2)
                .focus(() -> over(way("path"), List.of()))
                .marks(() -> points("path", 2, FIRE))
                .lines(this::drawn)
                .puts(a -> point("path", a.at()))
                .card(c -> {
                    c.line(say("path.about"));
                    walked(c, "path");
                    slide(c, say("wide"), "width", 3, 0.5, 12, 0.5, AsksChase::n);
                    c.line(far().replace('\n', ' '));
                });
        ask("pace", Icon.EASE, GOLD).says(this::pace).focus(() -> over(way("path"), runner())).lines(this::drawn).card(c -> {
            double[] each = {3.6, 4.4, 5.2};
            String[] names = {"easy", "usual", "hard"};
            for (int i = 0; i < 3; i++) {
                double v = each[i];
                c.tile(i == 0 ? Icon.EASE : i == 1 ? Icon.WALK : Icon.ALERT, say(names[i]), num("speed", 4.4) == v, () -> put("speed", new com.google.gson.JsonPrimitive(v)));
            }
            slide(c, say("speed.bps"), "speed", 4.4, 1, 8, 0.1, AsksChase::n);
            slide(c, say("grace"), "grace", 40, 0, 200, 10, v -> say("sec", n(v / 20)));
            c.line(num("speed", 4.4) >= RUNS ? "! " + say("pace.never") : say("pace.runs", n(RUNS)));
        });
        ends("saved", "then", Icon.STAR, BLUE);
        ends("caught", "caught", Icon.LOOP, VIOLET);
    }

    private List<Body> runner() {
        List<Vec3> way = way("path");
        if (!o().has("npc") || way.size() < 2) return List.of();
        Vec3 d = way.get(1).subtract(way.get(0));
        return List.of(new Body(text("npc", ""), way.get(0), (float) Math.toDegrees(Math.atan2(-d.x, d.z)), "mce:run"));
    }

    private String far() {
        double l = length(way("path"));
        return l == 0 ? say("nowhere") : say("path.long", n(Math.round(l)), n(Math.round(l / RUNS)));
    }

    private String pace() {
        return say("bps", n(num("speed", 4.4))) + "\n" + say("grace.short", n(num("grace", 40) / 20));
    }

    private void drawn(SpotLines lines) {
        List<Vec3> way = way("path");
        lines.way(way, 0, FIRE);
        lines.way(way, num("width", 3), SIDE);
    }
}
