package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Something heavy for several players (D283): where its handles are, how many have to hold them and for how long. */
final class AsksEffort extends AsksMachine {
    AsksEffort(AskScreen on) {
        super(on);
        ask("effort.points", Icon.PUSH, GOLD)
                .says(() -> say("effort.has", size()) + "\n" + look("wheel"))
                .lacks(() -> size() == 0)
                .focus(this::all)
                .marks(() -> {
                    List<Ask.Mark> out = new ArrayList<>(points("points", 1, MIDDLE));
                    if (size() > 0) out.add(way(way("points").getFirst()));
                    return out;
                })
                .puts(a -> point("points", a.at()))
                .card(c -> looks(c, "wheel", "wheel:TURN", "lever:PUSH", "winch:LINK", "none:CROSS"));
        ask("effort.need", Icon.NPC, BLUE)
                .says(() -> say("effort.people", n(num("need", 1))) + "\n" + say("sec", n(num("holds", 8))))
                .lacks(() -> num("need", 1) > size())
                .fields("text")
                .focus(this::all)
                .card(c -> {
                    slide(c, say("effort.needs"), "need", 1, 1, Math.max(2, size()), 1, v -> n(v));
                    slide(c, say("effort.holds"), "holds", 8, 1, 120, 1, v -> say("sec", n(v)));
                    c.button(is("falls", true) ? Icon.CHECK : Icon.CROSS, say("effort.falls"), () -> turn("falls", true));
                    c.button(is("strict", false) ? Icon.CHECK : Icon.CROSS, say("effort.strict"), () -> turn("strict", false));
                    c.line(say(is("strict", false) ? "effort.always" : "effort.fewer"));
                });
        ask("effort.npc", Icon.NPC, GREEN)
                .says(() -> o().has("npc") ? called("npc", "npc") : say("effort.npc.none"))
                .who(() -> text("npc", ""))
                .lacks(() -> o().has("npc") && (size() < 2 || !session.known.has("npc", text("npc", ""))))
                .focus(this::all)
                .card(c -> {
                    pick(c, say("npc"), "npc", "npc");
                    if (o().has("npc")) c.button(Icon.CROSS, say("effort.npc.off"), () -> {
                        remember();
                        o().remove("npc");
                        on.changed();
                    });
                    c.line(say("effort.npc.how"));
                });
        ask("effort.mover", Icon.UP, TEAL).fields("mover").says(() -> o().has("mover") ? text("mover", "") : say("nothing")).focus(this::all).card(c -> c.line(say("effort.mover.how")));
        ends("effort.then", "then", Icon.STAR, GREEN).focus(this::all);
        ask("effort.time", Icon.WAIT, BLUE)
                .says(() -> num("lasts", 0) == 0 ? say("power.endless") : say("sec", n(num("lasts", 0))))
                .focus(this::all)
                .card(c -> {
                    slide(c, say("effort.lasts"), "lasts", 0, 0, 300, 5, v -> v == 0 ? say("power.endless") : say("sec", n(v)));
                    c.line(say("power.off", net.minecraft.client.resources.language.I18n.get("mce.editor.piece.effort_off")));
                });
        ends("effort.lost", "lost", Icon.ALERT, RED).lacks(() -> num("lasts", 0) == 0 && !list("lost").isEmpty()).focus(this::all);
    }

    private int size() {
        return o().get("points") instanceof JsonArray a ? a.size() : 0;
    }

    @Override
    Focus all() {
        List<Vec3> at = way("points");
        return at.size() < 2 ? round(5, 5) : over(at, List.of());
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
        if (all.isEmpty()) all.add(numbers(middle()));
        look.add("places", all);
        if (size() == 0) look.getAsJsonObject("what").add("look", new JsonPrimitive("none")); // none yet
    }
}
