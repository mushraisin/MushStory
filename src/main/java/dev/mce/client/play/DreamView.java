package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.math.Axis;
import com.mojang.serialization.JsonOps;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Action;
import dev.mce.data.model.Dream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The eyes close, and what is seen when they open is not the world (D97). */
final class DreamView extends PlayView {
    private static final int CLOSE = 18, OPEN = 46, BLINK = 12;

    private record Adrift(BlockState state, Vec3 at, float turn, float speed, float size) {}

    private final PlayTools tools;
    private final RandomSource random = RandomSource.create();
    private final List<Adrift> adrift = new ArrayList<>();
    private Dream what;
    private boolean there;
    /** Ticks since the lids began to close, or to open; -1: they do nothing. */
    private int closing = -1, opening = -1;
    /** How much of a blink is over: opens faster. */
    private boolean quick, white;

    private int age, gather;
    private float ahead;
    private MceSounds.Loop air;

    DreamView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        if (o.has("close")) {
            close();
            return;
        }
        if (o.has("blink")) {
            open(true);
            return;
        }
        int now = o.get("now").getAsInt();
        o.remove("now");
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> what = (Dream) a);
        if (what == null) return;
        white = what.kind() == Dream.Kind.MEMORY;
        if (now == 0) {
            close();
            return;
        }
        boolean came = !there;
        there = true;
        if (!came) return;
        open(false);
        gather = 12;
        ahead = Minecraft.getInstance().player.getYRot();
        tools.picture().hold("dream", what.picture(), what.kind() == Dream.Kind.NIGHTMARE ? 0.45f : 0.75f, 1);
        quiet();
        air = new MceSounds.Loop("dream_" + what.kind().id, 1);
        Minecraft.getInstance().getSoundManager().play(air);
        air.level(0.8f);
    }

    private void close() {
        closing = 0;
        opening = -1;
        MceSounds.play(white ? "dream_flash" : "dream_sleep", 1, 0.8f);
    }

    private void open(boolean quick) {
        closing = -1;
        opening = 0;
        this.quick = quick;
    }

    private void quiet() {
        if (air != null) air.end();
        air = null;
    }

    private void leave() {
        there = false;
        adrift.clear();
        quiet();
        tools.picture().hold("dream", null, 1, 1);
    }

    @Override
    void off(JsonObject o) {
        if (there) open(false);
        else closing = -1;
        leave();
    }

    @Override
    void reset() {
        leave();
        closing = opening = -1;
        what = null;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        if (closing >= 0) closing++;
        if (closing > CLOSE + 40) closing = -1; // the server has changed its mind
        if (opening >= 0 && ++opening > (quick ? BLINK : OPEN)) opening = -1;
        if (!there || what == null) return;
        if (gather > 0 && --gather == 0 && what.drifts()) gather(p);
        switch (what.kind()) {
            case DREAM -> around(p, ParticleTypes.END_ROD, age % 5 == 0 ? 1 : 0, 0.012);
            case MEMORY -> around(p, ParticleTypes.WHITE_ASH, 6, 0);
            case NIGHTMARE -> {
                around(p, ParticleTypes.ASH, 14, 0);
                if (age % 24 == 0) around(p, ParticleTypes.CRIMSON_SPORE, 3, 0);
            }
        }
    }

    private void around(LocalPlayer p, ParticleOptions what, int n, double up) {
        for (int i = 0; i < n; i++)
            p.level()
                    .addParticle(
                            what,
                            p.getX() + random.triangle(0, 14),
                            p.getEyeY() + random.triangle(1, 6),
                            p.getZ() + random.triangle(0, 14),
                            0,
                            up,
                            0);
    }

    /** Pieces of the place itself: what lies open near the player. */
    private void gather(LocalPlayer p) {
        List<BlockState> found = new ArrayList<>();
        for (int i = 0; i < 1500 && found.size() < 40; i++) {
            BlockPos at =
                    p.blockPosition().offset(random.nextInt(19) - 9, random.nextInt(9) - 5, random.nextInt(19) - 9);
            BlockState s = p.level().getBlockState(at);
            if (s.isAir() || s.getRenderShape() != RenderShape.MODEL || !s.isSolidRender(p.level(), at)) continue;
            if (p.level().getBlockState(at.above()).isAir()) found.add(s);
        }
        if (found.isEmpty()) return;
        double most = Math.min(26, Math.max(10, what.far() * 0.8));
        for (int i = 0; i < 46; i++) {
            double a = random.nextDouble() * Mth.TWO_PI, far = 6 + random.nextDouble() * (most - 6);
            Vec3 at = p.position().add(Math.cos(a) * far, random.triangle(5, 9), Math.sin(a) * far);
            if (!p.level().getBlockState(BlockPos.containing(at)).isAir()) continue;
            adrift.add(new Adrift(
                    found.get(random.nextInt(found.size())),
                    at,
                    random.nextFloat() * 360,
                    (float) random.triangle(0, 0.5),
                    random.nextInt(4) == 0 ? 0.9f : 0.3f + random.nextFloat() * 0.35f));
        }
    }

    // --- the picture ---

    /** How much of the dream there is: it comes and goes behind closed eyes. */
    private boolean seen() {
        return there && what != null;
    }

    @Override
    boolean cloudless() {
        return seen();
    }

    @Override
    void sky(RenderLevelStageEvent e) {
        if (seen()) DreamSky.draw(e, what.kind(), ahead);
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (!seen() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || adrift.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float t = age + e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        var pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        for (Adrift a : adrift) {
            pose.pushPose();
            double bob = Math.sin(t * 0.03 + a.turn) * 0.5;
            pose.translate(a.at.x - eye.x, a.at.y - eye.y + bob, a.at.z - eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(a.turn + t * a.speed));
            pose.mulPose(Axis.XP.rotationDegrees(a.turn * 0.4f + t * a.speed * 0.6f));
            pose.scale(a.size, a.size, a.size);
            pose.translate(-0.5, -0.5, -0.5);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(a.at));
            mc.getBlockRenderer()
                    .renderSingleBlock(
                            a.state,
                            pose,
                            buffers,
                            LightTexture.pack(Math.max(4, LightTexture.block(light)), LightTexture.sky(light)),
                            OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch();
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        if (!seen()) return;
        float far = (float) Math.min(e.getFarPlaneDistance(), what.far());
        e.setNearPlaneDistance(far * (what.kind() == Dream.Kind.NIGHTMARE ? 0.05f : 0.3f));
        e.setFarPlaneDistance(far);
        e.setFogShape(FogShape.SPHERE);
        e.setCanceled(true);
    }

    @Override
    void fogColor(ViewportEvent.ComputeFogColor e) {
        if (!seen()) return;
        int c = DreamSky.tone(what.kind()).haze();
        e.setRed((c >> 16 & 255) / 255f);
        e.setGreen((c >> 8 & 255) / 255f);
        e.setBlue((c & 255) / 255f);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        if (!seen()) return;
        float t = age + (float) e.getPartialTick();
        float wide = what.kind() == Dream.Kind.NIGHTMARE ? 0.06f : 0.025f;
        e.setFOV(e.getFOV() * (1 + wide * Mth.sin(t * 0.035f)));
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        if (!seen() || what.kind() == Dream.Kind.MEMORY) return;
        float t = age + (float) e.getPartialTick();
        e.setRoll(e.getRoll() + 1.1f * Mth.sin(t * 0.021f));
    }

    /** 0 open, 1 closed. */
    private float lids(float partial) {
        if (closing >= 0) return ease(Mth.clamp((closing + partial) / (CLOSE - 2), 0, 1));
        if (opening < 0) return 0;
        float t = (opening + partial) / (quick ? BLINK : OPEN);
        if (quick || white) return 1 - ease(Math.min(1, t * 1.05f));
        // they open a little, fall shut once more, then open for good
        float[] at = {1, 1, 0.55f, 0.92f, 0.3f, 0};
        float k = Math.min(0.999f, t) * (at.length - 1);
        return Mth.lerp(ease(k - (int) k), at[(int) k], at[(int) k + 1]);
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float shut = lids(partial);
        if (shut <= 0.003f) return;
        if (!white) {
            lids(g, shut);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 350);
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFFFFF8E8, shut));
        g.pose().popPose();
    }

    /** The eyes of the player, shut from 0 to 1. */
    static void lids(GuiGraphics g, float shut) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 350);
        int w = g.guiWidth(), h = g.guiHeight(), step = 4;
        float half = h / 2f + step * 3;
        for (int x = 0; x < w; x += step) {
            float side = (x + step / 2f) / w * 2 - 1;
            float lid = half * (shut + (1 - shut) * side * side * 0.75f * Math.min(1, shut * 4));
            int y = Math.round(lid / step) * step;
            g.fill(x, 0, x + step, y - 2 * step, 0xFF000000);
            g.fill(x, h - y + 2 * step, x + step, h, 0xFF000000);
            for (int k = 0; k < 4; k++) { // the edge is soft, in whole dots
                int c = Ui.fade(0xFF000000, 0.8f - k * 0.2f);
                g.fill(x, y - 2 * step + k * step, x + step, y - step + k * step, c);
                g.fill(x, h - y + step - k * step, x + step, h - y + 2 * step - k * step, c);
            }
        }
        g.pose().popPose();
    }
}
