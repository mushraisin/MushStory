package dev.mce.editor;

import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Beings come up around a place (D269). */
final class AsksSummon extends Asks {
    AsksSummon(AskScreen on) {
        super(on);
        ask("beings", Icon.SPAWN, RED)
                .says(() -> called("entity", "entity") + " x" + n(num("count", 1)))
                .thing(() -> QuestPlan.egg(text("entity", "")))
                .lacks(() -> text("entity", "").isEmpty())
                .focus(this::place)
                .card(c -> {
                    pick(c, say("being"), "entity", "entity");
                    slide(c, say("count"), "count", 1, 1, 32, 1, AsksSummon::n);
                    c.tile(Icon.KILL, say("angry"), is("angry", true), () -> put("angry", new JsonPrimitive(true)));
                    c.tile(Icon.EASE, say("calm"), !is("angry", true), () -> put("angry", new JsonPrimitive(false)));
                });
        ask("where", Icon.REACH, TEAL)
                .says(() -> (o().has("anchor") ? on.form.values.name("anchor", text("anchor", "")) : say("player")) + "\n" + say("blocks", n(num("radius", 6))))
                .focus(this::place)
                .card(c -> {
                    pick(c, say("place"), "anchor", "anchor");
                    slide(c, say("around"), "radius", 6, 0, 48, 1, AsksSummon::n);
                    if (o().has("anchor")) c.button(Icon.CROSS, say("player"), () -> {
                        remember();
                        o().remove("anchor");
                        on.changed();
                    });
                });
        ends("beaten", "then", Icon.STAR, BLUE);
    }

    private Focus place() {
        Vec3 at = frame().map(f -> new Vec3(f.x(), f.y(), f.z())).orElseGet(() -> net.minecraft.client.Minecraft.getInstance().player.position());
        double r = Math.max(1, num("radius", 6));
        return new Focus(at, around(at, r), r, List.of());
    }
}
