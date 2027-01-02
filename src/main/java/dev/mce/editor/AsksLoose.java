package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.Action;
import dev.mce.data.model.Loose;
import dev.mce.editor.StudioStage.Focus;
import dev.mce.runtime.physics.Bodies;
import dev.mce.runtime.scene.LooseWay;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** Blocks come loose (D289): which ones, what holds them, where they are pushed and brought to. About how they go is seen in the picture. */
final class AsksLoose extends AsksBody {
    private static final int HOOK = 0xFFFF9A50, PUSHED = 0xFFFF7A6A, GOAL = 0xFF7FE0A0, FAR = 24;

    AsksLoose(AskScreen on) {
        super(on);
        Ask body = corners(ask("loose.body", Icon.FIELD, GOLD))
                .says(() -> (body() == null || empty() && !o().has("block") ? say("none") : size(body())) + (o().has("block") ? "\n" + called("block", "block") : ""))
                .lacks(() -> !o().has("from") || empty() && !o().has("block"))
                .focus(this::all)
                .lines(this::boxes);
        var both = body.card;
        body.card(c -> {
            if (!Bodies.there()) c.line(say("loose.mod"));
            both.accept(c);
            pick(c, say("loose.block"), "block", "block");
            if (o().has("block")) c.button(Icon.CROSS, say("loose.block.off"), () -> drop("block"));
            else c.line(say("loose.block.how"));
        });
        ask("loose.holds", Icon.LINK, TEAL)
                .says(() -> say("holds." + holds()) + (o().has("hook") ? "\n" + say("loose.hook.own") : ""))
                .focus(this::all)
                .lines(this::boxes)
                .marks(() -> hangs() && hook() != null ? List.of(new Ask.Mark(hook(), "", HOOK, to -> o().add("hook", local(to)), null, null)) : List.of())
                .puts(a -> {
                    if (hangs()) put("hook", local(a.at()));
                })
                .card(c -> {
                    kinds(c, "holds", "falls", "falls:SHRINK", "rope:LINK", "door:TURN", "wheel:LOOP", "floats:UP");
                    if (!hangs()) return;
                    c.line(say("loose.hook." + holds()));
                    if (holds().equals("door")) c.line(say("loose.hook.side"));
                    if (o().has("hook")) c.button(Icon.CROSS, say("loose.hook.off"), () -> drop("hook"));
                });
        ask("loose.push", Icon.PUSH, RED)
                .says(() -> (o().has("push") ? say("loose.speed.is", n(num("speed", 5))) : say("nothing")) + (num("harm", 0) > 0 ? "\n" + say("loose.harm") + ": " + n(num("harm", 0)) : ""))
                .focus(this::all)
                .lines(this::boxes)
                .marks(() -> mark("push", PUSHED))
                .puts(a -> put("push", local(a.at())))
                .card(c -> {
                    if (o().has("push")) {
                        slide(c, say("loose.speed"), "speed", 5, 0.5, 30, 0.5, v -> n(v));
                        c.button(Icon.CROSS, say("loose.push.off"), () -> drop("push"));
                    }
                    slide(c, say("loose.harm"), "harm", 0, 0, 20, 1, v -> v == 0 ? say("nothing") : n(v));
                });
        ask("loose.goal", Icon.GOAL, BLUE)
                .says(() -> say(o().has("goal") ? "loose.goal.set" : "loose.goal.none") + (is("drag", true) ? "\n" + say("loose.drag") : ""))
                .focus(this::all)
                .lines(this::boxes)
                .marks(() -> mark("goal", GOAL))
                .puts(a -> put("goal", local(a.at())))
                .card(c -> {
                    c.button(is("drag", true) ? Icon.CHECK : Icon.CROSS, say("loose.drag.may"), () -> turn("drag", true));
                    c.line(say(o().has("goal") ? "loose.goal.how" : holds().equals("falls") ? "loose.goal.rest" : "loose.goal.now"));
                    if (o().has("goal")) c.button(Icon.CROSS, say("loose.goal.off"), () -> drop("goal"));
                });
        ends("loose.then", "then", Icon.STAR, GREEN).focus(this::all);
        ask("loose.end", Icon.WAIT, VIOLET)
                .says(() -> (num("lasts", 0) == 0 ? say("power.endless") : say("sec", n(num("lasts", 0)))) + "\n" + say(is("back", true) ? "loose.back" : "loose.gone"))
                .focus(this::all)
                .card(c -> {
                    slide(c, say("power.lasts"), "lasts", 0, 0, 300, 5, v -> v == 0 ? say("power.endless") : say("sec", n(v)));
                    c.tile(Icon.UNDO, say("loose.back"), is("back", true), () -> drop("back"));
                    c.tile(Icon.DESPAWN, say("loose.gone"), !is("back", true), () -> put("back", new com.google.gson.JsonPrimitive(false)));
                    c.line(say("loose.anew"));
                    c.line(say("power.off", net.minecraft.client.resources.language.I18n.get("mce.editor.piece.loose_off")));
                });
    }

    private String holds() {
        return text("holds", "falls");
    }

    private boolean hangs() {
        return holds().matches("rope|door|wheel");
    }

    private void drop(String field) {
        remember();
        o().remove(field);
        on.changed();
    }

    private List<Ask.Mark> mark(String field, int color) {
        Vec3 at = o().has(field) ? world(o().getAsJsonArray(field)) : null;
        return at == null ? List.of() : List.of(new Ask.Mark(at, "", color, to -> o().add(field, local(to)), null, null));
    }

    private Loose what() {
        return Action.CODEC.parse(JsonOps.INSTANCE, o()).result().orElse(null) instanceof Loose l ? l : null;
    }

    private Vec3 hook() {
        if (o().has("hook")) return world(o().getAsJsonArray("hook"));
        Loose l = what();
        List<Vec3> at = l == null ? List.of() : places(l);
        return at.isEmpty() ? null : LooseWay.hook(l, body(), at.getFirst(), l.push().isPresent() ? at.get(3) : null);
    }

    /** All its places in the world, or none. */
    private List<Vec3> places(Loose l) {
        List<Vec3> out = new ArrayList<>();
        if (frame().isEmpty()) return out;
        for (var v : l.points()) {
            var w = frame().get().toWorld(v);
            out.add(new Vec3(w.x(), w.y(), w.z()));
        }
        return out;
    }

    @Override
    AABB body() {
        Loose l = what();
        if (l == null || !o().has("from")) return null;
        List<Vec3> at = places(l);
        return at.isEmpty() ? null : AABB.encapsulatingFullBlocks(BlockPos.containing(at.get(0)), BlockPos.containing(at.get(1)));
    }

    private Focus all() {
        AABB r = body();
        if (r == null) return Focus.HERE;
        List<Vec3> at = new ArrayList<>(List.of(new Vec3(r.minX, r.minY, r.minZ), new Vec3(r.maxX, r.maxY, r.maxZ)));
        for (String f : new String[] {"hook", "push", "goal"}) if (o().has(f)) at.add(world(o().getAsJsonArray(f)));
        if (holds().equals("falls")) at.add(new Vec3(r.minX, r.minY - falls(r), r.minZ));
        return over(at, List.of());
    }

    private void boxes(SpotLines l) {
        if (body() != null) l.box(body(), BODY);
    }

    /** Air under it, in blocks. */
    private static double falls(AABB r) {
        var level = Minecraft.getInstance().level;
        for (int d = 1; d <= FAR; d++)
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(r.minX + 0.5, r.minY - d, r.minZ + 0.5), BlockPos.containing(r.maxX - 0.5, r.minY - d, r.maxZ - 0.5)))
                if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return d - 1;
        return FAR;
    }

    @Override
    void shows() {
        Loose l = what();
        if (l == null || body() == null || empty() || on.asks("loose.body")) { // its blocks are clicked there
            gone();
            return;
        }
        JsonObject o = new JsonObject();
        JsonArray all = new JsonArray();
        places(l).forEach(v -> all.add(AsksPower.numbers(v)));
        o.add("mover", o());
        o.add("places", all);
        o.addProperty("falls", falls(body()));
        NeoForge.EVENT_BUS.post(new TryPlayEvent("mover", true, o.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("mover", false, "{}"));
    }
}
