package dev.mce.editor;

import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** A ray of light (D282): what it strikes, where it comes from, whether its foot goes, what it does to those in it. */
final class AsksRay extends AsksPower {
    private static final int HIGH = 60;

    AsksRay(AskScreen on) {
        super(on);
        ask("ray.at", Icon.GOAL, GOLD)
                .says(() -> say("ray.width") + ": " + n(num("width", 2)))
                .focus(this::all)
                .lines(this::edge)
                .marks(this::mark)
                .puts(a -> {
                    remember();
                    to(a.at());
                    on.changed();
                })
                .card(c -> {
                    slide(c, say("ray.width"), "width", 2, 0.5, 24, 0.5, v -> n(v));
                    tones(c);
                });
        ask("ray.from", Icon.SKY, BLUE)
                .says(() -> say("ray.long") + ": " + n(way().length()) + "\n" + (slant() < 1 ? say("ray.straight") : say("ray.slant") + ": " + n(slant())))
                .focus(this::all)
                .lines(this::edge)
                .puts(a -> put("from", local(a.at())))
                .card(c -> {
                    Vec3 w = way();
                    double far = Math.max(1, w.length()), slant = slant(), turn = heading();
                    bar(c, say("ray.long"), far, 4, 200, 1, n(far), v -> comes(v, slant, turn));
                    bar(c, say("ray.slant"), slant, 0, 85, 1, n(slant) + "°", v -> comes(far, v, turn));
                    if (slant >= 1) bar(c, say("ray.turn"), turn, 0, 355, 5, n(turn) + "°", v -> comes(far, slant, v));
                    c.line(say("ray.from.about"));
                });
        ask("ray.does", Icon.SPARK, RED)
                .says(() -> say("harm.has", n(num("harm", 0) / 2)) + (is("lifts", false) ? "\n" + say("ray.lifts") : ""))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    slide(c, say("ray.harm"), "harm", 0, 0, 40, 1, v -> say("hearts", n(v / 2)));
                    c.button(is("lifts", false) ? Icon.CHECK : Icon.CROSS, say("ray.lifts"), () -> turn("lifts", false));
                });
        ask("ray.goes", Icon.WALK, VIOLET)
                .says(() -> say("ray.goes." + goes()))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    c.tile(Icon.PUT, say("ray.goes.stands"), goes().equals("stands"), () -> goes(0, false));
                    c.tile(Icon.LOOP, say("ray.goes.round"), goes().equals("round"), () -> goes(8, false));
                    c.tile(Icon.EYE, say("ray.goes.seeks"), goes().equals("seeks"), () -> goes(16, true));
                    if (goes().equals("stands")) return;
                    slide(c, say("ray.wander"), "wander", 8, 1, 64, 1, v -> n(v));
                    slide(c, say("ray.pace"), "pace", 3, 0.5, 20, 0.5, v -> say("float.speed", n(v)));
                });
        time("ray_off");
        ends("ray.hit", "hit", Icon.ALERT, TEAL).focus(this::all);
        ends("power.then", "then", Icon.STAR, GREEN).focus(this::all);
    }

    @Override
    double usualSeconds() {
        return 1;
    }

    // --- how its foot goes ---

    private String goes() {
        return num("wander", 0) <= 0 ? "stands" : is("seeks", false) ? "seeks" : "round";
    }

    private void goes(double wander, boolean seeks) {
        remember();
        o().remove("seeks");
        if (wander == 0) o().remove("wander");
        else if (num("wander", 0) <= 0) o().addProperty("wander", wander);
        if (seeks) o().addProperty("seeks", true);
        on.changed();
    }

    // --- where it comes from ---

    /** Its other end goes along. */
    @Override
    void to(Vec3 at) {
        Vec3 way = way();
        super.to(at);
        o().add("from", local(at.add(way)));
    }

    @Override
    Vec3 source() {
        Vec3 from = o().has("from") ? world(o().getAsJsonArray("from")) : null;
        return from == null || from.distanceToSqr(middle()) < 0.01 ? middle().add(0, HIGH, 0) : from;
    }

    private Vec3 way() {
        return source().subtract(middle());
    }

    /** Degrees away from straight up. */
    private double slant() {
        Vec3 w = way();
        return Math.toDegrees(Math.atan2(w.horizontalDistance(), w.y));
    }

    /** From which side: 0 is the north, 90 the east. */
    private double heading() {
        Vec3 w = way();
        double d = Math.toDegrees(Math.atan2(w.x, -w.z));
        return w.horizontalDistance() < 0.05 ? 0 : (d + 360) % 360;
    }

    private void comes(double far, double slant, double turn) {
        double s = Math.toRadians(slant), t = Math.toRadians(turn), wide = far * Math.sin(s);
        o().add("from", local(middle().add(Math.sin(t) * wide, far * Math.cos(s), -Math.cos(t) * wide)));
        tree.dirty = true;
        on.changed();
    }

    private static void bar(Card c, String words, double now, double min, double max, double step, String says, java.util.function.DoubleConsumer does) {
        c.slider(words, says, Math.clamp((now - min) / (max - min), 0, 1), step / (max - min), part -> does.accept(Math.round((min + part * (max - min)) / step) * step));
    }

    @Override
    Focus all() {
        return round(16, Math.max(8, num("wander", 0) + 4));
    }

    @Override
    void edge(SpotLines l) {
        l.ring(middle(), num("width", 2) / 2, EDGE);
        if (num("wander", 0) > 0) l.ring(middle(), num("wander", 0), MIDDLE);
        l.way(List.of(middle(), source()), 0, EDGE);
    }
}
