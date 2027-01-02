package dev.mce.editor;

import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.Gun;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;

/** A large weapon that stands somewhere (D283): which one, where it looks, how it shoots. It shoots by itself in the picture. */
final class AsksGun extends AsksMachine {
    AsksGun(AskScreen on) {
        super(on);
        ask("gun.look", Icon.ARROW, GOLD)
                .says(() -> look("ballista"))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> looks(c, "ballista", "ballista:ARROW", "cannon:BREAK", "ray:SPARK"));
        ask("gun.at", Icon.FIELD, BLUE)
                .says(() -> num("sweep", 70) >= 180 ? say("gun.round") : say("gun.sides", n(num("sweep", 70))))
                .focus(this::all)
                .lines(this::edge)
                .marks(() -> List.of(mark().getFirst(), way(middle())))
                .puts(a -> put("at", local(a.at())))
                .card(c -> {
                    slide(c, say("gun.sweep"), "sweep", 70, 5, 180, 5, v -> v >= 180 ? say("gun.round") : say("degrees", n(v)));
                    c.line(say("gun.pull"));
                });
        ask("gun.shot", Icon.BREAK, RED)
                .says(() -> say("gun.harm") + ": " + n(num("harm", 20)) + "\n" + say("gun.reload") + ": " + say("sec", n(num("reload", 1.6))))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    slide(c, say("gun.harm"), "harm", 20, 0, 100, 1, v -> n(v));
                    slide(c, say("gun.reload"), "reload", 1.6, 0.1, 10, 0.1, v -> say("sec", n(v)));
                    slide(c, say("gun.speed"), "speed", 55, 0, 75, 5, v -> v == 0 ? say("gun.ray") : say("gun.blocks", n(v)));
                    slide(c, say("gun.burst"), "burst", 0, 0, 16, 0.5, v -> v == 0 ? say("nothing") : say("gun.wide", n(v)));
                    c.line(say("gun.blow", n(Gun.BLOW)));
                });
        ask("gun.item", Icon.GIVE, TEAL)
                .says(() -> o().has("item") ? called("item", "item") : say("gun.endless"))
                .focus(this::all)
                .card(c -> {
                    c.tile(Icon.STAR, say("gun.free"), !o().has("item"), () -> {
                        remember();
                        o().remove("item");
                        on.changed();
                    });
                    c.tile(Icon.GIVE, say("gun.thing"), o().has("item"), () -> {
                        if (!o().has("item")) put("item", new JsonPrimitive("minecraft:arrow"));
                        on.pick(row("item"));
                    });
                });
        ends("gun.used", "used", Icon.PUSH, GREEN).focus(this::all);
        time("gun_off");
        ends("power.then", "then", Icon.STAR, GREEN).focus(this::all);
    }

    @Override
    Focus all() {
        return round(5, 5);
    }

    /** How far it turns to both sides. */
    @Override
    void edge(SpotLines l) {
        double most = num("sweep", 70);
        if (most >= 180) l.ring(middle(), 4, EDGE);
        else l.fan(middle(), 4, turned(), most, EDGE);
    }
}
