package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.mce.data.model.Lens.Shows;
import java.io.IOException;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

/** The picture of the world as a thing before the eyes shows it (D115). */
final class LensPaint {
    /** Words on a wall that are seen only through it. */
    record Words(String text, Vec3 at, float yaw, float size, int color) {}

    /** What the picture depends on. */
    static final class Sight {
        Shows shows = Shows.NIGHT;
        int color;
        float reach, power, near;
    }

    private static ShaderInstance shader;
    private RenderTarget copy, beings;

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "lens"),
                            DefaultVertexFormat.POSITION),
                    s -> shader = s);
        } catch (IOException x) {
            shader = null; // then the world stays as it is
        }
    }

    private static RenderTarget fit(RenderTarget was, RenderTarget main) {
        RenderTarget t = was == null ? new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX) : was;
        if (t.width != main.width || t.height != main.height) t.resize(main.width, main.height, Minecraft.ON_OSX);
        return t;
    }

    /** Draws those the thing is about into a picture of their own, and the words into both. */
    void figures(RenderLevelStageEvent e, Predicate<Entity> who, Predicate<Entity> cold, List<Words> words) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        var to = mc.renderBuffers().bufferSource();
        to.endBatch();
        Vec3 eye = e.getCamera().getPosition();
        words.forEach(w -> write(w, eye, to));
        to.endBatch();
        beings = fit(beings, main);
        beings.setClearColor(0, 0, 0, 0);
        beings.clear(Minecraft.ON_OSX);
        beings.bindWrite(true);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var all = mc.getEntityRenderDispatcher();
        all.setRenderShadow(false);
        for (boolean chill : new boolean[] {false, true}) {
            RenderSystem.setShaderColor(chill ? 0.05f : 1, chill ? 0.3f : 0.9f, chill ? 1 : 0.75f, 1);
            for (Entity x : mc.level.entitiesForRendering()) {
                if (x == mc.player || !who.test(x) || cold.test(x) != chill) continue;
                Vec3 at = x.getPosition(partial).subtract(eye);
                all.render(
                        x,
                        at.x,
                        at.y,
                        at.z,
                        x.getViewYRot(partial),
                        partial,
                        new PoseStack(),
                        to,
                        LightTexture.FULL_BRIGHT);
            }
            if (chill) words.forEach(w -> write(w, eye, to));
            to.endBatch();
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
        all.setRenderShadow(true);
        main.bindWrite(true);
    }

    /** Written by an unsteady hand: no letter stands like the one before. */
    private static void write(Words w, Vec3 eye, MultiBufferSource to) {
        Font font = Minecraft.getInstance().font;
        PoseStack pose = new PoseStack();
        Vec3 at = w.at.subtract(eye);
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - w.yaw));
        float k = w.size / 7;
        String[] lines = w.text.split("\n");
        for (int row = 0; row < lines.length; row++) {
            float x = -font.width(lines[row]) / 2f, y = (row - lines.length / 2f) * 11;
            for (int i = 0; i < lines[row].length(); i++) {
                String one = lines[row].substring(i, i + 1);
                float a = (float) Relief.noise(i * 7 + row, one.hashCode()) - 0.5f,
                        b = (float) Relief.noise(i, 31 + row * 5 + one.hashCode()) - 0.5f;
                pose.pushPose();
                pose.scale(k, -k, k);
                pose.translate(x + font.width(one) / 2f, y + a * 2.4f, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(b * 22));
                pose.scale(1 + a * 0.3f, 1.15f + b * 0.5f, 1);
                font.drawInBatch(
                        one,
                        -font.width(one) / 2f,
                        0,
                        0xFF000000 | w.color,
                        false,
                        pose.last().pose(),
                        to,
                        Font.DisplayMode.POLYGON_OFFSET,
                        0,
                        LightTexture.FULL_BRIGHT);
                pose.popPose();
                x += font.width(one);
            }
        }
    }

    /** Lays the finished picture anew. */
    void lay(RenderLevelStageEvent e, Sight s) {
        if (shader == null || beings == null) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (beings.width != main.width || beings.height != main.height) return;
        copy = fit(copy, main);
        copy.copyDepthFrom(main);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        int w = main.width, h = main.height;
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> shader);
        shader.setSampler("Picture", copy.getColorTextureId());
        shader.setSampler("Depth", copy.getDepthTextureId());
        shader.setSampler("Beings", beings.getColorTextureId());
        shader.setSampler("BeingsDepth", beings.getDepthTextureId());
        Matrix4f back = new Matrix4f(e.getProjectionMatrix())
                .mul(e.getModelViewMatrix())
                .invert();
        float clock = Util.getMillis() % 1_000_000 / 1000f;
        shader.safeGetUniform("Back").set(back);
        shader.safeGetUniform("Shows").set((float) s.shows.ordinal());
        shader.safeGetUniform("Tint")
                .set((s.color >> 16 & 255) / 255f, (s.color >> 8 & 255) / 255f, (s.color & 255) / 255f);
        shader.safeGetUniform("Reach").set(s.reach);
        shader.safeGetUniform("Clock").set(clock);
        shader.safeGetUniform("Power").set(s.power);
        shader.safeGetUniform("Near").set(s.near);
        shader.safeGetUniform("Ring").set(clock / 2.4f % 1 * s.reach * 1.2f);
        shader.safeGetUniform("Dot").set((float) Math.max(1, mc.getWindow().getGuiScale()));
        shader.safeGetUniform("Wide").set((float) w / h);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
