package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.mce.client.sky.OwnPaint;
import java.io.IOException;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** What the camera of a screen sees, in few dots, and the screen that shows it (D285). */
final class TapePicture implements AutoCloseable {
    static final int WIDE = 192, TALL = 144;
    /** As on the server: how high and how wide the camera sees at one block. */
    private static final float HIGH = 0.72f;

    private static ShaderInstance shader;

    private TextureTarget target;

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("mce", "tape"), DefaultVertexFormat.POSITION_TEX_COLOR), s -> shader = s);
        } catch (IOException x) {
            shader = null; // then the screens stay dark
        }
    }

    /** Takes the picture anew. */
    void take(GlassRoom room, Vec3 eye, Vec3 aim, List<? extends Entity> who, MultiBufferSource.BufferSource to) {
        Minecraft mc = Minecraft.getInstance();
        if (target == null) target = new TextureTarget(WIDE, TALL, true, Minecraft.ON_OSX);
        float[] air = RenderSystem.getShaderFogColor().clone();
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        to.endBatch();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        float day = room.open() ? Mth.clamp(Mth.cos(mc.level.getTimeOfDay(1) * Mth.TWO_PI) * 2 + 0.5f, 0.04f, 1) : 0;
        target.setClearColor(0.62f * day, 0.74f * day, 0.92f * day, 1);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        RenderSystem.setShaderFogStart(200);
        RenderSystem.setShaderFogEnd(400);
        Vector3f way = aim.subtract(eye).normalize().toVector3f();
        Vector3f up = Math.abs(way.y) > 0.98f ? new Vector3f(0, 0, 1) : new Vector3f(0, 1, 0);
        Matrix4f turn = new Matrix4f().lookAlong(way, up), lens = new Matrix4f().setPerspective(2 * (float) Math.atan(HIGH), WIDE / (float) TALL, 0.06f, 60);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(lens, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.getModelViewStack().pushMatrix().set(turn);
        RenderSystem.applyModelViewMatrix();
        Vector3f shift = room.from.subtract(eye).toVector3f();
        room.draw(turn, shift, lens, false, target);
        PoseStack pose = new PoseStack();
        pose.translate(shift.x, shift.y, shift.z);
        room.bodies(pose, to);
        var all = mc.getEntityRenderDispatcher();
        all.setRenderShadow(false);
        for (Entity x : who) {
            Vec3 at = x.position().subtract(eye);
            all.render(x, at.x, at.y, at.z, x.getYRot(), 1, new PoseStack(), to, room.light(x.position().add(0, 1, 0)));
        }
        to.endBatch();
        all.setRenderShadow(true);
        target.bindWrite(false);
        room.draw(turn, shift, lens, true, target);
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
        RenderSystem.setShaderFogColor(air[0], air[1], air[2], air[3]);
        RenderTarget main = mc.getMainRenderTarget();
        main.bindWrite(true);
    }

    /**
     * The screen itself.
     *
     * @param pose at its left lower corner as one looks at it, its sides one block long
     * @param snow how much of it is only noise
     */
    void show(PoseStack pose, float wide, float tall, int tone, float snow, float lit) {
        if (shader == null) return;
        Matrix4f at = new Matrix4f(pose.last().pose());
        OwnPaint.draw(shader, () -> {
            RenderSystem.setShader(() -> shader);
            if (target != null) RenderSystem.setShaderTexture(0, target.getColorTextureId());
            shader.safeGetUniform("Look").set((float) tone);
            shader.safeGetUniform("Snow").set(target == null ? 1f : snow);
            shader.safeGetUniform("Clock").set(Util.getMillis() % 600_000 / 1000f);
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            int l = Math.round(255 * lit);
            var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            b.addVertex(at, 0, 0, 0).setUv(0, 0).setColor(l, l, l, 255);
            b.addVertex(at, wide, 0, 0).setUv(1, 0).setColor(l, l, l, 255);
            b.addVertex(at, wide, tall, 0).setUv(1, 1).setColor(l, l, l, 255);
            b.addVertex(at, 0, tall, 0).setUv(0, 1).setColor(l, l, l, 255);
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.enableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        });
    }

    @Override
    public void close() {
        if (target != null) target.destroyBuffers();
        target = null;
    }
}
