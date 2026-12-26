package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.ui.Cuboids;
import dev.mce.client.ui.Keys;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.play.Beam;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** A beam, mirrors to turn and crystals to light (D86, D163). */
final class BeamsView extends PlayView {
    private static final double REACH = 5;
    /** More lights than these are not worth their price. */
    private static final int LAMPS = 6;

    private final PlayTools tools;

    private static final class Riddle {
        Vec3 source;
        double yaw;
        List<Vec3> mirrors, crystals;
        List<Double> turns;
        /** Where the mirrors are drawn; they follow the turns. */
        float[] drawn, before;

        float[] shine;
        int color;
        boolean done;
        /** When all of them shone at last. */
        int solved = -1;

        String level;
        Beam.Way way = new Beam.Way(List.of(), Set.of());
    }

    private final Map<String, Riddle> all = new HashMap<>();
    private Riddle aimed;
    private int mirror = -1, age;

    BeamsView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        Riddle s = new Riddle();
        s.source = vec(o.getAsJsonArray("source"));
        s.yaw = o.get("yaw").getAsDouble();
        s.mirrors = points(o, "places");
        s.crystals = points(o, "ends");
        s.turns = new ArrayList<>();
        o.getAsJsonArray("turns").forEach(t -> s.turns.add(t.getAsDouble()));
        s.color = o.has("color") ? Integer.parseInt(o.get("color").getAsString().substring(1), 16) : 0xFFE08A;
        s.done = o.get("done").getAsBoolean();
        s.level = o.get("level").getAsString();
        Riddle was = all.put(name(o), s);
        if (was != null) s.solved = s.done && !was.done ? age : was.solved;
        boolean same = was != null && was.turns.size() == s.turns.size();
        s.drawn = same ? was.drawn : new float[s.turns.size()];
        if (!same)
            for (int i = 0; i < s.drawn.length; i++) s.drawn[i] = s.turns.get(i).floatValue();
        s.before = s.drawn.clone();
        s.shine = was != null && was.shine.length == s.crystals.size() ? was.shine : new float[s.crystals.size()];
    }

    private static String name(JsonObject o) {
        return o.has("name") ? o.get("name").getAsString() : "";
    }

    @Override
    void off(JsonObject o) {
        all.remove(name(o));
    }

    @Override
    void reset() {
        all.clear();
    }

    private static boolean here(Riddle s) {
        return Minecraft.getInstance().level.dimension().location().toString().equals(s.level);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        aimed = null;
        mirror = -1;
        double near = REACH;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (Riddle s : all.values()) {
            if (!here(s)) continue;
            List<Double> now = new ArrayList<>();
            for (int i = 0; i < s.drawn.length; i++) {
                s.before[i] = s.drawn[i];
                float left = Mth.wrapDegrees(s.turns.get(i).floatValue() - s.drawn[i]);
                s.drawn[i] += Math.abs(left) < 0.3f ? left : left * 0.4f;
                now.add((double) s.drawn[i]);
            }
            s.way = Beam.of(s.source, s.yaw, s.mirrors, now, s.crystals, Beam.walls(p.level()));
            for (int i = 0; i < s.shine.length; i++)
                s.shine[i] += ((s.way.lit().contains(i) ? 1 : 0) - s.shine[i]) * 0.2f;
            if (!free || s.done) continue;
            for (int i = 0; i < s.mirrors.size(); i++) {
                Vec3 to = s.mirrors.get(i).add(0, -0.2, 0).subtract(eye);
                double on = to.dot(look);
                Vec3 off = to.subtract(look.scale(on));
                if (on < 0 || on > near || off.horizontalDistance() > 0.55 || Math.abs(off.y) > 1) continue;
                near = on;
                aimed = s;
                mirror = i;
            }
        }
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        if (aimed == null || !e.isUseItem()) return;
        e.setCanceled(true);
        e.setSwingHand(true);
        JsonObject o = new JsonObject();
        o.addProperty("mirror", mirror);
        for (var n : all.entrySet()) if (n.getValue() == aimed) o.addProperty("name", n.getKey());
        if (Minecraft.getInstance().player.isShiftKeyDown()) o.addProperty("back", true);
        send("beams", o);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (aimed == null) return;
        Minecraft mc = Minecraft.getInstance();
        var turn = new Keys.Does(mc.options.keyUse, I18n.get("mce.beams.turn"));
        Keys.row(g, mc.font, g.guiWidth() / 2, g.guiHeight() / 2 + 20, 1, List.of(turn));
    }

    // --- in the world ---

    @Override
    void world(RenderLevelStageEvent e) {
        boolean solid = e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (all.isEmpty() || !solid && e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false), time = age + partial;
        MultiBufferSource.BufferSource buffers =
                Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 eye = e.getCamera().getPosition();
        for (Riddle s : all.values()) {
            if (!here(s) || s.source.distanceTo(eye) > 128) continue;
            if (solid) {
                BeamThings.with(e.getPoseStack(), buffers, eye, t -> things(s, t, partial, time));
                lamps(s, eye);
            } else light(s, e.getPoseStack(), buffers, eye, time);
        }
        if (solid) buffers.endBatch();
    }

    private void things(Riddle s, BeamThings t, float partial, float time) {
        for (int i = 0; i < s.mirrors.size(); i++)
            t.mirror(s.mirrors.get(i), Mth.rotLerp(partial, s.before[i], s.drawn[i]), aimed == s && mirror == i);
        for (int i = 0; i < s.crystals.size(); i++) t.crystal(s.crystals.get(i), s.shine[i], s.color, time);
        t.lamp(s.source, (float) s.yaw, time);
    }

    /** It lights what is around: the lantern, where it is thrown back, and the crystals. */
    private void lamps(Riddle s, Vec3 eye) {
        lamp(s, "from", s.source, eye, 0xFFB45A, 2.4f, 7);
        List<Vec3> way = s.way.points();
        for (int i = 1; i < Math.min(way.size(), LAMPS); i++) lamp(s, "way" + i, way.get(i), eye, s.color, 0.9f, 4.5);
        for (int i = 0; i < Math.min(s.crystals.size(), LAMPS); i++)
            if (s.shine[i] > 0.05f) lamp(s, "end" + i, s.crystals.get(i), eye, s.color, 2.2f * s.shine[i], 8);
    }

    private void lamp(Riddle s, String who, Vec3 at, Vec3 eye, int color, float power, double range) {
        tools.lights()
                .add(
                        System.identityHashCode(s) + who,
                        at.subtract(eye).toVector3f(),
                        new Vec3(0, 1, 0).toVector3f(),
                        new Lamp(color, power, range, Optional.empty(), 0.35, 0.1, false, 0));
    }

    private void light(Riddle s, PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 eye, float time) {
        List<Vec3> way = s.way.points();
        float beat = 0.94f + 0.06f * Mth.sin(time * 0.3f);
        new BeamLight(pose, buffers.getBuffer(BeamLight.ray()), eye, time).rays(way, s.color, beat);
        buffers.endBatch(BeamLight.ray());
        var soft = new BeamLight(pose, buffers.getBuffer(Cuboids.shine()), eye, time);
        soft.dust(way, s.color);
        for (int i = 1; i < way.size(); i++)
            soft.star(way.get(i), i < way.size() - 1 ? 9 : 6, s.color, (i < way.size() - 1 ? 0.9f : 0.6f) * beat);
        for (int i = 0; i < s.crystals.size(); i++) {
            if (s.shine[i] <= 0.02f) continue;
            soft.star(s.crystals.get(i), 13, s.color, 0.55f * s.shine[i] * beat);
            soft.ground(s.crystals.get(i), s.color, s.shine[i]);
            if (s.solved >= 0) soft.wave(s.crystals.get(i), age - s.solved + time - age, s.color);
        }
        buffers.endBatch(Cuboids.shine());
    }
}
