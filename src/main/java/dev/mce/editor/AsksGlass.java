package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import dev.mce.runtime.play.RoomCut;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** A mirror or a window (D113, D287): where it hangs, what is in it, what it does when somebody looks. It hangs in the picture, too. */
final class AsksGlass extends Asks {
    private static final int SPOT = 0xFFFFD060, WAY = 0xFFFF9A4A;

    AsksGlass(AskScreen on) {
        super(on);
        ask("glass.at", Icon.FIELD, GOLD)
                .fields("frame")
                .says(() -> say("kind." + text("kind", "mirror")) + "\n" + n(num("wide", 2)) + " x " + n(num("tall", 3)))
                .focus(this::there)
                .marks(() -> {
                    Vec3 at = from();
                    List<Ask.Mark> out = new ArrayList<>();
                    out.add(new Ask.Mark(at, "", SPOT, to -> o().add("pos", local(to)), null, null));
                    out.add(new Ask.Mark(at.add(ahead().scale(2)), "", WAY, this::turns, null, null));
                    return out;
                })
                .puts(a -> put("pos", local(a.at())))
                .card(c -> {
                    kinds(c, "kind", "mirror", "mirror:MIRROR", "window:FIELD");
                    slide(c, say("glass.wide"), "wide", 2, 1, 8, 1, v -> n(v));
                    slide(c, say("glass.tall"), "tall", 3, 1, 6, 1, v -> n(v));
                    for (String g : new String[] {"clean", "old", "cracked"}) c.button(text("glass", "old").equals(g) ? Icon.CHECK : Icon.CROSS, say("glass." + g), () -> put("glass", g));
                    c.line(say("glass.at.how"));
                });
        ask("glass.shows", Icon.NPC, BLUE)
                .says(() -> o().has("room") ? say("glass.room") + "\n" + called("anchor", "room") : say("shows." + text("shows", "same")))
                .who(() -> text("shows", "").equals("other") ? text("npc", "") : "")
                .lacks(() -> text("shows", "").equals("other") && !session.known.has("npc", text("npc", "")) || text("kind", "mirror").equals("window") && !o().has("room"))
                .focus(this::front)
                .card(c -> {
                    if (text("kind", "mirror").equals("mirror")) {
                        kinds(c, "shows", "same", "same:FACE", "nobody:CROSS", "other:NPC", "late:WAIT", "still:PAUSE", "back:BACK");
                        if (text("shows", "").equals("other")) pick(c, say("npc"), "npc", "npc");
                        if (text("shows", "").equals("late")) slide(c, say("glass.late"), "late", 1.5, 0.5, 10, 0.5, v -> say("sec", n(v)));
                    }
                    pick(c, say("glass.room"), "anchor", "room");
                });
        ask("glass.guest", Icon.EYE, VIOLET)
                .says(() -> o().has("guest") ? called("npc", "guest") : say("glass.alone"))
                .who(() -> text("guest", ""))
                .lacks(() -> o().has("guest") && !session.known.has("npc", text("guest", "")))
                .focus(this::front)
                .card(c -> {
                    pick(c, say("npc"), "npc", "guest");
                    if (o().has("guest")) c.button(Icon.CROSS, say("glass.alone"), () -> {
                        remember();
                        o().remove("guest");
                        on.changed();
                    });
                    c.line(say("glass.guest.how"));
                });
        ask("glass.does", Icon.ALERT, RED)
                .fields("words")
                .says(() -> say("glass.does." + text("does", "nothing")) + "\n" + say("glass.after", n(num("looks", 2))))
                .lacks(() -> text("does", "").equals("writes") && text("words", "").isEmpty())
                .focus(this::front)
                .card(c -> {
                    String now = text("does", "nothing");
                    for (String[] d : new String[][] {{"nothing", "CROSS"}, {"writes", "PENCIL"}, {"reaches", "HUG"}, {"breaks", "BREAK"}})
                        c.tile(Icon.valueOf(d[1]), say("glass.does." + d[0]), now.equals(d[0]), () -> put("does", d[0]));
                    slide(c, say("glass.looks"), "looks", 2, 0, 30, 0.5, v -> say("sec", n(v)));
                    if (!now.equals("nothing")) c.button(Icon.PLAY, say("glass.try"), this::deed);
                });
        ends("glass.then", "then", Icon.STAR, GREEN).focus(this::front);
    }

    // --- where ---

    private Vec3 from() {
        Vec3 at = o().has("pos") ? world(o().getAsJsonArray("pos")) : null;
        return at != null ? at : frame().map(f -> new Vec3(f.x(), f.y(), f.z())).orElseGet(() -> Minecraft.getInstance().player.position());
    }

    private float base() {
        return frame().map(AnchorFrame::yaw).map(Number::floatValue).orElseGet(() -> Minecraft.getInstance().player.getYRot());
    }

    private Direction side() {
        return Direction.fromYRot(base() + num("turn", 0));
    }

    private Vec3 ahead() {
        return Vec3.atLowerCornerOf(side().getNormal());
    }

    private void turns(Vec3 to) {
        Vec3 way = to.subtract(from());
        if (way.horizontalDistance() < 0.3) return;
        double yaw = Math.toDegrees(Math.atan2(-way.x, way.z));
        o().addProperty("turn", (int) Mth.wrapDegrees(Direction.fromYRot(yaw).toYRot() - Direction.fromYRot(base()).toYRot()));
    }

    private Vec3 hangs() {
        return RoomCut.hang(Minecraft.getInstance().level, from(), side(), (int) num("wide", 2), true, 3);
    }

    /** The eye comes from the south; so the whole room is seen, the mirror among the rest. */
    private Focus there() {
        Vec3 at = hangs();
        return new Focus(at, around(at, 2), 3, List.of());
    }

    /** As whoever looks into it sees it. */
    private Focus front() {
        double tall = num("tall", 3), far = 1.2 + Math.max(num("wide", 2), tall);
        Vec3 at = hangs().add(0, tall / 2, 0);
        return new Focus(at, null, 0, List.of(), at.subtract(ahead().scale(far)).add(ahead().yRot((float) Math.PI / 2).scale(far * 0.18)));
    }

    // --- it hangs in the picture ---

    private JsonObject seen(boolean first) {
        JsonObject o = new JsonObject();
        o.addProperty("name", "");
        o.addProperty("of", "look");
        o.addProperty("first", first);
        if (!first) return o;
        var level = Minecraft.getInstance().level;
        boolean mirror = text("kind", "mirror").equals("mirror");
        int wide = (int) num("wide", 2), tall = (int) num("tall", 3);
        o.add("at", AsksPower.numbers(hangs()));
        o.addProperty("look", side().get2DDataValue());
        o.addProperty("mirror", mirror);
        o.addProperty("wide", wide);
        o.addProperty("tall", tall);
        o.addProperty("frame", text("frame", ""));
        o.addProperty("glass", List.of("clean", "old", "cracked").indexOf(text("glass", "old")));
        o.addProperty("border", text("border", "carved"));
        o.addProperty("shows", text("shows", "same"));
        o.addProperty("late", num("late", 1.5));
        o.addProperty("looks", 0);
        o.addProperty("does", text("does", "nothing"));
        o.addProperty("words", text("words", ""));
        if (o().has("npc")) o.add("npc", o().get("npc"));
        if (o().has("guest")) o.add("guest", o().get("guest"));
        Optional<AnchorFrame> there = o().has("room") ? session.known.place(text("room", ""), level) : Optional.empty();
        if (there.isEmpty()) return o;
        Vec3 spot = new Vec3(there.get().x(), there.get().y(), there.get().z());
        Direction way = Direction.fromYRot(there.get().yaw());
        Vec3 at = RoomCut.hang(level, spot, way, wide, mirror, 1.5);
        o.add("from", AsksPower.numbers(at));
        o.addProperty("way", way.get2DDataValue());
        o.add("room", RoomCut.cut(level, RoomCut.box(at, way, wide, tall, mirror)));
        return o;
    }

    private void deed() {
        shows();
        JsonObject now = seen(false);
        now.add("deed", new JsonPrimitive(true));
        NeoForge.EVENT_BUS.post(new TryPlayEvent("glass", true, now.toString()));
    }

    @Override
    void shows() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("glass", true, seen(true).toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("glass", false, seen(false).toString()));
    }
}
