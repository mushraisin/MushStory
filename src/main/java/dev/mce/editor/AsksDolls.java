package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Many figures (D286): where they stand, what they are made of, what they do while nobody looks. */
final class AsksDolls extends AsksMachine {
    AsksDolls(AskScreen on) {
        super(on);
        ask("dolls.points", Icon.FIELD, GOLD)
                .says(() -> say("dolls.has", way("points").size()))
                .lacks(() -> way("points").isEmpty())
                .focus(this::all)
                .marks(() -> {
                    List<Ask.Mark> out = new ArrayList<>(points("points", 1, MIDDLE));
                    if (!way("points").isEmpty()) out.add(way(way("points").getFirst()));
                    return out;
                })
                .puts(a -> point("points", a.at()))
                .card(c -> c.line(say("dolls.points.how")));
        ask("dolls.npc", Icon.NPC, VIOLET)
                .says(() -> called("npc", "npc") + (o().has("material") ? "\n" + called("block", "material") : ""))
                .who(() -> text("npc", ""))
                .lacks(() -> !session.known.has("npc", text("npc", "")))
                .focus(this::all)
                .card(c -> {
                    pick(c, say("npc"), "npc", "npc");
                    pick(c, say("dolls.material"), "block", "material");
                    if (o().has("material")) c.button(Icon.CROSS, say("dolls.alive"), () -> {
                        remember();
                        o().remove("material");
                        on.changed();
                    });
                    c.line(say("dolls.npc.how"));
                });
        ask("dolls.turns", Icon.TURN, BLUE)
                .says(() -> say("turns." + text("turns", "head")) + (is("shifts", false) ? "\n" + say("dolls.shifts") : "") + (num("near", 0) > 0 ? "\n" + say("dolls.near") + ": " + n(num("near", 0)) : ""))
                .focus(this::all)
                .card(c -> {
                    kinds(c, "turns", "head", "head:FACE", "body:TURN", "not:CROSS");
                    c.button(is("shifts", false) ? Icon.CHECK : Icon.CROSS, say("dolls.shifts"), () -> turn("shifts", false));
                    slide(c, say("dolls.near"), "near", 0, 0, 16, 1, v -> v == 0 ? say("dolls.stay") : n(v));
                    c.line(say("dolls.turns.how"));
                });
        ask("dolls.count", Icon.EYE, TEAL)
                .says(() -> num("count", 0) == 0 ? say("dolls.never") : say("dolls.times", n(num("count", 0))))
                .lacks(() -> num("count", 0) == 0 && !list("then").isEmpty())
                .focus(this::all)
                .card(c -> {
                    slide(c, say("dolls.count"), "count", 0, 0, 20, 1, v -> v == 0 ? say("dolls.never") : n(v));
                    slide(c, say("power.lasts"), "lasts", 0, 0, 300, 5, v -> v == 0 ? say("power.endless") : say("sec", n(v)));
                    c.line(say("power.off", net.minecraft.client.resources.language.I18n.get("mce.editor.piece.dolls_off")));
                });
        ends("dolls.then", "then", Icon.STAR, GREEN).focus(this::all);
    }

    @Override
    Focus all() {
        List<Vec3> at = way("points");
        return at.size() < 2 ? round(4, 4) : over(at, List.of());
    }

    @Override
    Vec3 origin() {
        List<Vec3> at = way("points");
        return at.isEmpty() ? null : at.getFirst();
    }

    @Override
    void more(JsonObject look) {
        super.more(look);
        JsonArray all = new JsonArray();
        way("points").forEach(p -> all.add(numbers(p)));
        look.add("places", all);
    }
}
