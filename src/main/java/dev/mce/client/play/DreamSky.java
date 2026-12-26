package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.look.Tint;
import dev.mce.client.sky.SkyStage;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Dream;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** The sky of a dream (D97): it begins with the colour of the haze, so nobody sees where the world ends. */
final class DreamSky {
    private static final ResourceLocation MOON =
            ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
    private static final int RINGS = 12, SIDES = 24;

    /** @param haze of the air and the horizon; @param above right over the head */
    record Tone(int haze, int middle, int above) {}

    static Tone tone(Dream.Kind kind) {
        return switch (kind) {
            case DREAM -> new Tone(Tint.DREAM_DREAM_LOW.now(), Tint.DREAM_DREAM_MIDDLE.now(), Tint.DREAM_DREAM_HIGH.now());
            case MEMORY -> new Tone(Tint.DREAM_MEMORY_LOW.now(), Tint.DREAM_MEMORY_MIDDLE.now(), Tint.DREAM_MEMORY_HIGH.now());
            case NIGHTMARE -> new Tone(Tint.DREAM_NIGHTMARE_LOW.now(), Tint.DREAM_NIGHTMARE_MIDDLE.now(), Tint.DREAM_NIGHTMARE_HIGH.now());
        };
    }

    private DreamSky() {}

    /** @param ahead where the player looked when it began: the moon is there */
    static void draw(RenderLevelStageEvent e, Dream.Kind kind, float ahead) {
        dome(e, tone(kind), 1, () -> {
            if (kind != Dream.Kind.MEMORY) moon(ahead, kind == Dream.Kind.NIGHTMARE);
        });
    }

    /** Another sky, and on it what {@code then} draws. */
    static void dome(RenderLevelStageEvent e, Tone tone, float alpha, Runnable then) {
        Matrix4f see = e.getModelViewMatrix();
        RenderSystem.getModelViewStack().pushMatrix().set(see);
        RenderSystem.applyModelViewMatrix();
        SkyStage.open();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int r = -1; r < RINGS; r++) {
            float a0 = r < 0 ? -90 : 90f * r / RINGS, a1 = 90f * (r + 1) / RINGS;
            int c0 = Ui.fade(at(tone, a0), alpha), c1 = Ui.fade(at(tone, a1), alpha);
            for (int s = 0; s < SIDES; s++) {
                float t0 = Mth.TWO_PI * s / SIDES, t1 = Mth.TWO_PI * (s + 1) / SIDES;
                dot(b, a0, t0, c0);
                dot(b, a0, t1, c0);
                dot(b, a1, t1, c1);
                dot(b, a1, t0, c1);
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        then.run();
        RenderSystem.enableCull();
        SkyStage.close();
        RenderSystem.disableBlend();
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static int at(Tone t, float up) {
        if (up <= 4) return t.haze;
        float k = (up - 4) / 86;
        return k < 0.35f ? Ui.mix(t.haze, t.middle, k / 0.35f) : Ui.mix(t.middle, t.above, (k - 0.35f) / 0.65f);
    }

    private static void dot(BufferBuilder b, float up, float turn, int c) {
        float a = up * Mth.DEG_TO_RAD, far = 60;
        b.addVertex(far * Mth.cos(a) * Mth.cos(turn), far * Mth.sin(a), far * Mth.cos(a) * Mth.sin(turn))
                .setColor(c);
    }

    /** The full moon of the game, far too large and low. */
    private static void moon(float ahead, boolean red) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, MOON);
        RenderSystem.blendFuncSeparate(
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
        if (red) RenderSystem.setShaderColor(0.95f, 0.22f, 0.14f, 0.8f);
        else RenderSystem.setShaderColor(0.40f, 0.43f, 0.46f, 1); // light upon light: more would be a white spot
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        Matrix4f m =
                new Matrix4f().rotateY(Mth.PI - ahead * Mth.DEG_TO_RAD + 0.36f).rotateX(0.3f);
        float s = 34;
        b.addVertex(m, -s, -s, -60).setUv(0, 0.5f);
        b.addVertex(m, s, -s, -60).setUv(0.25f, 0.5f);
        b.addVertex(m, s, s, -60).setUv(0.25f, 0);
        b.addVertex(m, -s, s, -60).setUv(0, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
    }
}
