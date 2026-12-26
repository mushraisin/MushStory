package dev.mce.client.play;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.look.Tint;
import dev.mce.client.sky.OwnPaint;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** While two fight, there is night around them and a large moon behind the other one (D161). Nothing in the world changes. */
public final class DuelNight {
    private static final ResourceLocation MOON =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/duel/moon.png");
    /** The moon stands so far beside the way to the other one, and so high. */
    private static final float BESIDE = 9, HIGH = 9.5f, SIZE = 13.5f;

    private DuelNight() {}

    /**
     * @param yaw the way to the other one when it began
     * @param much 0 to 1: how far it has become night
     */
    public static void sky(RenderLevelStageEvent e, float yaw, float much) {
        if (much <= 0.01f) return;
        DreamSky.dome(e, new DreamSky.Tone(Tint.DUEL_LOW.now(), Tint.DUEL_MIDDLE.now(), Tint.DUEL_HIGH.now()), much, () -> {
            stars(much);
            moon(yaw, much);
        });
    }

    /** The ground becomes dark before the two are drawn, so they stand out from it. */
    public static void ground(RenderLevelStageEvent e, float much) {
        if (much <= 0.01f) return;
        var stage = e.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) shade(Tint.DUEL_GROUND.part(16), Tint.DUEL_GROUND.part(8), Tint.DUEL_GROUND.part(0), much);
        else if (stage == RenderLevelStageEvent.Stage.AFTER_WEATHER) shade(0.92f, 0.88f, 0.98f, much);
    }

    public static void fog(ViewportEvent.ComputeFogColor e, float much) {
        e.setRed(Mth.lerp(much, e.getRed(), 0x3A / 255f));
        e.setGreen(Mth.lerp(much, e.getGreen(), 0x24 / 255f));
        e.setBlue(Mth.lerp(much, e.getBlue(), 0x36 / 255f));
    }

    /** Takes light from everything but the sky. When it is dark anyway, it takes less. */
    private static void shade(float red, float green, float blue, float much) {
        OwnPaint.plain(() -> darken(red, green, blue, much));
    }

    private static void darken(float red, float green, float blue, float much) {
        var level = Minecraft.getInstance().level;
        float day = level == null ? 1 : Mth.clamp((level.getSkyDarken(1) - 0.2f) / 0.8f, 0, 1), k = much * (0.25f + 0.75f * day);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_GREATER); // the sky is as far as it goes
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderSystem.setProjectionMatrix(new Matrix4f(), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float r = Mth.lerp(k, 1, red), g = Mth.lerp(k, 1, green), a = Mth.lerp(k, 1, blue), z = 0.99999f;
        b.addVertex(-1, -1, z).setColor(r, g, a, 1);
        b.addVertex(1, -1, z).setColor(r, g, a, 1);
        b.addVertex(1, 1, z).setColor(r, g, a, 1);
        b.addVertex(-1, 1, z).setColor(r, g, a, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void stars(float much) {
        Random random = new Random(161);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 260; i++) {
            float up = 12 + 74 * (float) Math.sqrt(random.nextFloat()), turn = random.nextFloat() * 360, s = 0.07f + random.nextFloat() * 0.09f;
            Matrix4f m = new Matrix4f().rotateY(turn * Mth.DEG_TO_RAD).rotateX(up * Mth.DEG_TO_RAD);
            int c = Math.round(255 * much * (0.25f + 0.6f * random.nextFloat())) << 24 | (random.nextInt(4) == 0 ? 0xF2D6B8 : 0xB8C4E8);
            b.addVertex(m, -s, -s, -58).setColor(c);
            b.addVertex(m, s, -s, -58).setColor(c);
            b.addVertex(m, s, s, -58).setColor(c);
            b.addVertex(m, -s, s, -58).setColor(c);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void moon(float yaw, float much) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, MOON);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f m = new Matrix4f().rotateY(Mth.PI - (yaw + BESIDE) * Mth.DEG_TO_RAD).rotateX(HIGH * Mth.DEG_TO_RAD);
        int c = Math.round(255 * much) << 24 | 0xFFFFFF;
        b.addVertex(m, -SIZE, -SIZE, -58).setUv(0, 1).setColor(c);
        b.addVertex(m, SIZE, -SIZE, -58).setUv(1, 1).setColor(c);
        b.addVertex(m, SIZE, SIZE, -58).setUv(1, 0).setColor(c);
        b.addVertex(m, -SIZE, SIZE, -58).setUv(0, 0).setColor(c);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
