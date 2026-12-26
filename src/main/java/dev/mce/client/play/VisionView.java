package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Seeing what has been here (D85): hold the key, the world fades and the footprints glow. */
final class VisionView extends PlayView {

    private record Trace(int i, List<Feet.Foot> feet, Vec3 end, String text, int color, boolean path) {}

    private final PlayTools tools;
    private final FocusView focus;
    private final List<Trace> all = new ArrayList<>();
    private final Set<Integer> seen = new HashSet<>();
    private String level = "";
    private int age, asked;

    VisionView(PlayTools tools, FocusView focus) {
        this.tools = tools;
        this.focus = focus;
    }

    @Override
    void on(JsonObject o) {
        focus.traces(true);
        all.clear();
        seen.clear();
        o.getAsJsonArray("seen").forEach(s -> seen.add(s.getAsInt()));
        level = o.get("level").getAsString();
        JsonArray ways = o.getAsJsonArray("ways");
        for (int i = 0; i < ways.size(); i++) {
            JsonObject t = o.getAsJsonArray("traces").get(i).getAsJsonObject();
            List<Vec3> way = new ArrayList<>();
            ways.get(i).getAsJsonArray().forEach(p -> way.add(vec(p.getAsJsonArray())));
            int color = t.has("color")
                    ? Integer.parseInt(t.get("color").getAsString().substring(1), 16)
                    : Tint.VISION_LIGHT.now();
            String text = t.has("text") ? tools.text().apply(t.get("text").getAsString()) : "";
            all.add(new Trace(i, feet(way), way.get(way.size() - 1), text, color, way.size() > 1));
        }
    }

    private static List<Feet.Foot> feet(List<Vec3> way) {
        List<Feet.Foot> out = new ArrayList<>();
        double left = 0;
        for (int i = 1; i < way.size(); i++) {
            Vec3 a = way.get(i - 1), d = way.get(i).subtract(a);
            double far = d.length();
            float yaw = (float) Mth.atan2(-d.x, d.z);
            for (double s = left; s < far && out.size() < 600; s += Feet.STEP) {
                out.add(Feet.step(a.add(d.scale(s / far)), yaw, out.size() % 2 == 0, 1));
                left = s + Feet.STEP - far;
            }
        }
        return out;
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        focus.traces(false);
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        if (asked > 0) asked--;
        if (!focus.on() || asked > 0 || focus.open(1) < 0.5f) return;
        for (Trace t : all) {
            if (seen.contains(t.i) || t.end.distanceTo(p.position()) > 2.6) continue;
            asked = 20;
            JsonObject o = new JsonObject();
            o.addProperty("at", t.i);
            send("vision", o);
            Minecraft.getInstance()
                    .getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1));
        }
    }

    private boolean here() {
        return Minecraft.getInstance().level.dimension().location().toString().equals(level);
    }

    @Override
    void world(RenderLevelStageEvent e) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false), o = focus.open(partial);
        if (o < 0.02f || !here() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Vec3 eye = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers =
                Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer c = buffers.getBuffer(RenderType.debugQuads());
        for (Trace t : all) {
            int n = t.feet.size();
            for (int i = 0; i < n; i++) {
                Feet.Foot f = t.feet.get(i);
                double far = f.at().distanceTo(eye);
                if (far > Feet.FAR) continue;
                // a wave of light runs the way they went
                float wave = (float) Math.pow(0.5 + 0.5 * Math.cos((i * 0.42 - (age + partial) * 0.13)), 4);
                float alpha = o * (0.6f + 0.4f * wave) * (float) (1 - far / Feet.FAR);
                Feet.draw(c, pose, f, eye, t.color, alpha);
            }
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float o = focus.open(partial);
        if (o < 0.05f || !here()) return;
        var font = Minecraft.getInstance().font;
        for (Trace t : all) {
            Vec3 at = t.end.add(0, t.path ? 0.9 : 0.4, 0);
            double far = at.distanceTo(tools.screen().eye());
            if (far > Feet.FAR) continue;
            Projection.Spot s = tools.screen().of(g, at);
            if (s.behind()) continue;
            int x = Math.round(g.guiWidth() / 2f + s.x()), y = Math.round(g.guiHeight() / 2f + s.y());
            float beat = 1 + 0.12f * Mth.sin((age + partial) * 0.16f), alpha = o * (seen.contains(t.i) ? 0.6f : 1);
            Sign.EYE.medal(g, x, y, alpha);
            Dots.ring(g, x + 0.5f, y + 0.5f, 13 + (beat > 1 ? 1 : 0), 2, 0, 360, Ui.fade(0xFF000000 | t.color, alpha));
            if (!t.text.isEmpty() && (far < 7 || seen.contains(t.i))) {
                int half = Ui.ink(font, t.text) / 2 + 12;
                Game.slip(g, x - half, y + 17, x + half, y + 38, alpha);
                Game.centered(g, font, t.text, x + 0.5f, y + 24, Ui.text(Game.text(), alpha));
            }
        }
    }
}
