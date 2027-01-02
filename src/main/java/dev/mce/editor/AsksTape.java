package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** A screen with what a camera sees (D285): where it stands, where the camera hangs, who is in the picture. */
final class AsksTape extends AsksMachine {
    AsksTape(AskScreen on) {
        super(on);
        ask("tape.at", Icon.FIELD, GOLD)
                .says(() -> look("television"))
                .focus(() -> new Focus(middle(), around(middle(), 2), 2, List.of()))
                .marks(() -> {
                    List<Ask.Mark> out = new ArrayList<>(mark());
                    out.add(screen(middle()));
                    return out;
                })
                .puts(a -> {
                    put("at", local(a.at()));
                    Vec3 me = net.minecraft.client.Minecraft.getInstance().player.position();
                    if (me.distanceTo(a.at()) > 1) turnTo(a.at().subtract(me)); // whoever puts it there sees the picture
                    on.changed();
                })
                .card(c -> looks(c, "television", "television:FIELD", "monitor:SCENE", "none:CROSS"));
        ask("tape.eye", Icon.SCENE, BLUE)
                .says(() -> o().has("eye") ? say("tape.eye.set") : say("tape.eye.none"))
                .lacks(() -> !o().has("eye") || !o().has("aim"))
                .focus(() -> over(List.of(eye(), aim()), List.of()))
                .marks(() -> List.of(new Ask.Mark(eye(), "1", MIDDLE, to -> o().add("eye", local(to)), null, null), new Ask.Mark(aim(), "2", WAY, to -> o().add("aim", local(to)), null, null)))
                .lines(l -> l.way(List.of(eye(), aim()), 0, EDGE))
                .puts(a -> put(o().has("eye") ? "aim" : "eye", local(a.at())))
                .card(c -> {
                    c.button(Icon.EYE, say("tape.eye.here"), this::here);
                    c.line(say("tape.eye.how"));
                });
        ask("tape.live", Icon.PLAY, TEAL)
                .says(() -> is("live", true) ? say("tape.now") : say("tape.past") + "\n" + say("sec", n(num("length", 20))))
                .focus(this::front)
                .card(c -> {
                    c.tile(Icon.EYE, say("tape.now"), is("live", true), () -> put("live", new JsonPrimitive(true)));
                    c.tile(Icon.WAIT, say("tape.past"), !is("live", true), () -> put("live", new JsonPrimitive(false)));
                    for (String t : new String[] {"grey", "green", "color"}) c.button(text("tone", "grey").equals(t) ? Icon.CHECK : Icon.CROSS, say("tape.tone." + t), () -> put("tone", t));
                    if (!is("live", true)) slide(c, say("tape.length"), "length", 20, 4, 120, 2, v -> say("sec", n(v)));
                    c.line(say(is("live", true) ? "tape.now.how" : "tape.past.how"));
                });
        ask("tape.npc", Icon.NPC, VIOLET)
                .says(() -> o().has("npc") ? called("npc", "npc") + "\n" + say("tape.places", way("way").size()) : say("tape.nobody"))
                .who(() -> text("npc", ""))
                .lacks(() -> o().has("npc") && (way("way").isEmpty() || !session.known.has("npc", text("npc", ""))))
                .focus(() -> {
                    List<Vec3> all = new ArrayList<>(way("way"));
                    all.add(aim());
                    return over(all, List.of());
                })
                .marks(() -> points("way", 0, MIDDLE))
                .puts(a -> point("way", a.at()))
                .lines(l -> l.way(way("way"), 0, EDGE))
                .card(c -> {
                    pick(c, say("npc"), "npc", "npc");
                    if (o().has("npc")) {
                        pick(c, say("tape.anim"), "animation", "anim");
                        c.button(Icon.CROSS, say("tape.nobody"), () -> {
                            remember();
                            for (String f : List.of("npc", "way", "anim")) o().remove(f);
                            on.changed();
                        });
                    }
                    c.line(say(is("live", true) ? "tape.npc.now" : "tape.npc.past"));
                });
        ask("tape.looks", Icon.EYE, BLUE)
                .says(() -> num("looks", 0) == 0 ? say(is("live", true) ? "tape.at_once" : "tape.at_end") : say("sec", n(num("looks", 0))))
                .focus(this::front)
                .card(c -> {
                    slide(c, say("tape.looks"), "looks", 0, 0, 60, 1, v -> v == 0 ? say(is("live", true) ? "tape.at_once" : "tape.at_end") : say("sec", n(v)));
                    c.line(say("power.off", net.minecraft.client.resources.language.I18n.get("mce.editor.piece.tape_off")));
                });
        ends("tape.then", "then", Icon.STAR, GREEN).focus(this::front);
    }

    /** The picture itself, as a player sees it. */
    private Focus front() {
        Vec3 at = middle().add(0, 0.75, 0);
        return new Focus(at, null, 0, List.of(), ahead(at, 180, 2.6).add(0, 0.25, 0));
    }

    /** The place it looks to: it is turned to whoever looks at it. */
    private Ask.Mark screen(Vec3 at) {
        return new Ask.Mark(ahead(at, 180, 2), "", WAY, to -> {
            Vec3 way = at.subtract(to);
            if (way.horizontalDistance() < 0.3) return;
            turnTo(way);
        }, null, null);
    }

    private Vec3 eye() {
        Vec3 at = o().has("eye") ? world(o().getAsJsonArray("eye")) : null;
        return at == null ? middle().add(0, 3, 0) : at;
    }

    private Vec3 aim() {
        Vec3 at = o().has("aim") ? world(o().getAsJsonArray("aim")) : null;
        return at == null ? eye().add(4, -2, 0) : at;
    }

    /** The camera sees what the author sees now. */
    private void here() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        remember();
        o().add("eye", local(p.getEyePosition()));
        o().add("aim", local(p.getEyePosition().add(p.getLookAngle().scale(5))));
        on.changed();
    }

    @Override
    Focus all() {
        return round(4, 4);
    }

    @Override
    void more(JsonObject look) {
        super.more(look);
        JsonArray all = new JsonArray();
        for (Vec3 v : List.of(middle(), eye(), aim())) all.add(numbers(v));
        way("way").forEach(v -> all.add(numbers(v)));
        look.add("places", all);
    }
}
