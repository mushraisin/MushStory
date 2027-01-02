package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.Action;
import dev.mce.data.model.Mover;
import dev.mce.editor.StudioStage.Focus;
import dev.mce.runtime.scene.MoverWay;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** A building goes between places (D279): which one, where to, around what, who moves it, how fast. It goes in the picture all the time. */
final class AsksMover extends AsksBody {
    private static final int THERE = 0xFF7FE0A0, HINGE = 0xFFFF9A50, CALL = 0xFF70C8FF;
    private static final int MOST = 30, FAR = 48;

    private int stop;

    AsksMover(AskScreen on) {
        super(on);
        corners(ask("body", Icon.FIELD, GOLD))
                .says(() -> empty() ? say("none") : way().map(w -> size(w.rooms().getFirst())).orElse(""))
                .lacks(() -> !o().has("from") || !o().has("to") || empty())
                .focus(this::all)
                .lines(this::boxes);
        ask("route", Icon.ARROW, GREEN)
                .says(() -> list("stops").isEmpty() ? say("none") : say("route.has", list("stops").size()) + "\n" + told(now()))
                .lacks(() -> list("stops").isEmpty())
                .focus(this::all)
                .lines(this::boxes)
                .puts(a -> goes(a.block().above()))
                .card(this::where);
        ask("hinge", Icon.LOOP, TEAL)
                .says(() -> say(o().has("hinge") ? "hinge.own" : "hinge.middle"))
                .focus(this::all)
                .lines(this::boxes)
                .marks(() -> way().map(w -> List.of(new Ask.Mark(w.hinge().getCenter(), "", HINGE, null, null, null))).orElse(List.of()))
                .puts(a -> put("hinge", block(a.block())))
                .card(c -> {
                    c.line(say("hinge.about"));
                    c.line(say("hinge.bridge"));
                    if (o().has("hinge")) c.button(Icon.CROSS, say("hinge.middle"), () -> {
                        remember();
                        o().remove("hinge");
                        on.changed();
                    });
                });
        ask("go", Icon.POINTER, BLUE)
                .says(() -> say("go." + text("go", "called")) + (called() ? "\n" + say("go.blocks", way("calls").size()) : ""))
                .lacks(() -> called() && way("calls").isEmpty())
                .focus(this::all)
                .lines(this::boxes)
                .marks(() -> called() ? points("calls", 0, CALL).stream()
                        .map(m -> new Ask.Mark(m.at().add(0, 0.5, 0), m.words(), m.color(), null, null, m.away())).toList() : List.of())
                .puts(a -> {
                    if (!called()) return;
                    Vec3 at = a.block().getBottomCenter();
                    if (way("calls").stream().noneMatch(v -> v.distanceToSqr(at) < 0.3)) point("calls", at);
                })
                .card(c -> {
                    kinds(c, "go", "called", "called:POINTER", "always:LOOP", "now:PLAY");
                    if (called()) c.line(say("go.click"));
                    if (text("go", "").equals("always")) slide(c, say("rests"), "rests", 4, 0, 60, 0.5, v -> say("sec", n(v)));
                });
        ask("how", Icon.WAIT, RED)
                .says(() -> say("how.speed", n(num("speed", 3))) + "\n" + say("sound." + text("sound", "stone")))
                .focus(this::all)
                .lines(this::boxes)
                .card(c -> {
                    slide(c, say("speed"), "speed", 3, 0.5, 20, 0.5, v -> n(v));
                    kinds(c, "sound", "stone", "stone:SOUND", "wood:SOUND", "iron:SOUND", "water:SOUND", "none:CROSS");
                    if (list("stops").size() > 1) c.button(is("round", false) ? Icon.CHECK : Icon.CROSS, say("how.round"), () -> turn("round", false));
                });
        ends("there", "then", Icon.STAR, GREEN);
        ends("home", "back", Icon.BACK, VIOLET);
    }

    private boolean called() {
        return text("go", "called").equals("called");
    }

    // --- what it is now ---

    /** Empty while it is not whole. */
    private Optional<MoverWay> way() {
        AnchorFrame f = frame().orElse(null);
        if (f == null || !(Action.CODEC.parse(JsonOps.INSTANCE, o()).result().orElse(null) instanceof Mover m) || !m.whole()) return Optional.empty();
        return Optional.of(MoverWay.of(m, f, stop + 1));
    }

    @Override
    AABB body() {
        return way().map(w -> w.rooms().getFirst()).orElse(null);
    }

    private Focus all() {
        return way().map(w -> {
            List<Vec3> at = new ArrayList<>();
            for (AABB r : List.of(w.rooms().getFirst(), w.rooms().get(Math.min(stop + 1, w.rooms().size() - 1)))) {
                at.add(new Vec3(r.minX, r.minY, r.minZ));
                at.add(new Vec3(r.maxX, r.maxY, r.maxZ));
            }
            return over(at, List.of());
        }).orElse(Focus.HERE);
    }

    private void boxes(SpotLines l) {
        way().ifPresent(w -> {
            l.box(w.rooms().getFirst(), BODY);
            for (int i = 1; i < w.rooms().size(); i++) l.box(w.rooms().get(i), i == stop + 1 ? THERE : THERE & 0x60FFFFFF);
        });
    }

    // --- its stops ---

    private JsonObject now() {
        List<JsonObject> all = list("stops");
        if (all.isEmpty()) return null;
        stop = Math.clamp(stop, 0, all.size() - 1);
        return all.get(stop);
    }

    private String told(JsonObject s) {
        double[] m = move(s);
        List<String> out = new ArrayList<>();
        if (m[1] != 0) out.add(say(m[1] > 0 ? "route.up" : "route.down", n(Math.abs(m[1]))));
        double far = Math.hypot(m[0], m[2]);
        if (far > 0.1) out.add(say("route.far", n(far)));
        if (whole(s, "turn") != 0) out.add(say("route.turned"));
        if (whole(s, "tilt") != 0) out.add(say("route.tilted"));
        return out.isEmpty() ? say("route.same") : String.join(", ", out);
    }

    private static double[] move(JsonObject s) {
        double[] out = new double[3];
        if (s.get("move") instanceof JsonArray a) for (int i = 0; i < 3; i++) out[i] = a.get(i).getAsDouble();
        return out;
    }

    private static int whole(JsonObject s, String field) {
        return s.has(field) ? s.get(field).getAsInt() : 0;
    }

    private static void move(JsonObject s, double x, double y, double z) {
        JsonArray a = new JsonArray();
        for (double v : new double[] {x, y, z}) a.add(Math.round(v * 100) / 100.0);
        s.add("move", a);
    }

    /** Its hinge comes to this place. */
    private void goes(BlockPos to) {
        JsonObject s = now();
        MoverWay w = way().orElse(null);
        if (s == null || w == null) return;
        remember();
        AnchorFrame f = frame().orElseThrow();
        Vec3 by = to.getBottomCenter().subtract(w.hinge().getBottomCenter());
        var zero = f.toLocal(new dev.mce.data.model.V3(f.x() + by.x, f.y() + by.y, f.z() + by.z));
        move(s, zero.x(), zero.y(), zero.z());
        on.changed();
    }

    private void where(Card c) {
        List<JsonObject> all = list("stops");
        for (int i = 0; i < all.size(); i++) {
            int n = i;
            c.tile(Icon.ARROW, say("route.stop", i + 1), i == stop, () -> {
                stop = n;
                on.changed();
            });
        }
        if (all.size() < MOST) c.tile(Icon.PLUS, say("route.more"), false, () -> {
            remember();
            if (!(o().get("stops") instanceof JsonArray)) o().add("stops", new JsonArray());
            JsonObject s = new JsonObject();
            double[] last = all.isEmpty() ? new double[3] : move(all.getLast());
            move(s, last[0], last[1] + 6, last[2]);
            o().getAsJsonArray("stops").add(s);
            stop = all.size();
            on.changed();
        });
        JsonObject s = now();
        if (s == null) return;
        double[] m = move(s);
        c.slider(say("route.high"), n(m[1]), (m[1] + FAR) / (2 * FAR), 1 / (2.0 * FAR), part -> {
            move(s, m[0], Math.round(part * 2 * FAR - FAR), m[2]);
            on.changed();
        });
        c.button(Icon.LOOP, say("route.turn", whole(s, "turn") * 90), () -> step(s, "turn", (whole(s, "turn") + 1) % 4));
        int tilt = whole(s, "tilt");
        c.button(Icon.UP, say(tilt == 0 ? "route.tilt" : tilt > 0 ? "route.tilt.up" : "route.tilt.down"), () -> step(s, "tilt", tilt == 0 ? 1 : tilt > 0 ? -1 : 0));
        if (all.size() > 1) c.button(Icon.TRASH, say("route.less"), () -> {
            remember();
            o().getAsJsonArray("stops").remove(stop);
            on.changed();
        });
    }

    private void step(JsonObject s, String field, int to) {
        remember();
        if (to == 0) s.remove(field);
        else s.addProperty(field, to);
        on.changed();
    }

    // --- it goes in the picture ---

    @Override
    void shows() {
        AnchorFrame f = frame().orElse(null);
        boolean still = on.asks("body") || on.asks("hinge") || on.asks("go"); // its blocks are clicked there
        if (f == null || empty() || still || list("stops").isEmpty()) {
            gone();
            return;
        }
        now();
        JsonObject o = new JsonObject();
        o.add("mover", o());
        JsonArray at = new JsonArray();
        for (double v : new double[] {f.x(), f.y(), f.z(), f.yaw()}) at.add(v);
        o.add("frame", at);
        o.addProperty("stop", stop + 1);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("mover", true, o.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("mover", false, "{}"));
    }
}
