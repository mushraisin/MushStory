package dev.mce.client.play;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.look.Tint;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Stars all around instead of the sky of the world, and the dust a moth leaves (D91). */
final class NightSky {
    private static final int STARS = 900, MOST = 160;
    private static final int[] DUST = {0xF4FCFF, 0x9FDCFF, 0x55B4F2};

    private record Star(Vector3f way, float size, float bright, float shift) {}

    private static final class Mote {
        Vec3 at, go;
        float age, life, size;
        int color;
    }

    private final List<Star> stars = new ArrayList<>();
    private final List<Mote> dust = new ArrayList<>();
    private final Random random = new Random();
    private float due;
    /** How big the dust is beside what it usually is. */
    float grain = 1;

    NightSky() {
        Random r = new Random(24);
        for (int i = 0; i < STARS; i++) {
            Vector3f way = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian());
            if (way.length() < 0.01f) continue;
            boolean large = i % 9 == 0;
            stars.add(new Star(
                    way.normalize(),
                    large ? 0.0034f : 0.0019f,
                    0.18f + r.nextFloat() * (large ? 0.75f : 0.45f),
                    r.nextFloat() * 6));
        }
    }

    /** Paints over what the world has shown so far. */
    void sky(Camera camera, Matrix4f see) {
        RenderSystem.clearColor((Tint.NIGHT_MENU_DARK.now() >> 16) / 255f, (Tint.NIGHT_MENU_DARK.now() >> 8 & 255) / 255f, (Tint.NIGHT_MENU_DARK.now() & 255) / 255f, 1);
        RenderSystem.clear(GlConst.GL_COLOR_BUFFER_BIT | GlConst.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        // the game turns its picture only after the sky
        RenderSystem.getModelViewStack().pushMatrix().set(see);
        RenderSystem.applyModelViewMatrix();
        BufferBuilder b = begin(false);
        Vector3f side = new Vector3f(camera.getLeftVector()), up = new Vector3f(camera.getUpVector());
        double t = Util.getMillis() % 1_000_000 / 1000.0;
        for (Star s : stars) {
            float a = s.bright * (0.78f + 0.22f * (float) Math.sin(t * 1.3 + s.shift));
            quad(b, new Vector3f(s.way).mul(60), side, up, s.size * 60, (int) (a * 255) << 24 | 0xBFD6F4);
        }
        end(b);
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** Nothing but the dark. */
    static void empty() {
        RenderSystem.clearColor((Tint.NIGHT_MENU_DARK.now() >> 16) / 255f, (Tint.NIGHT_MENU_DARK.now() >> 8 & 255) / 255f, (Tint.NIGHT_MENU_DARK.now() & 255) / 255f, 1);
        RenderSystem.clear(GlConst.GL_COLOR_BUFFER_BIT | GlConst.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    /** No fog: everything of such a place is seen. */
    static void clear(ViewportEvent.RenderFog e) {
        e.setNearPlaneDistance(4000);
        e.setFarPlaneDistance(5000);
        e.setCanceled(true);
    }

    /** @param rate motes in a second */
    void dust(Vec3 at, Vec3 go, float rate, float dt) {
        due = Math.min(12, due + rate * dt);
        while (due >= 1 && dust.size() < MOST) {
            due--;
            Mote m = new Mote();
            m.at = at.add(gauss(0.13), gauss(0.1), gauss(0.13));
            m.go = go.scale(0.12).add(gauss(0.09), -0.10 - random.nextFloat() * 0.22, gauss(0.09));
            m.life = 0.9f + random.nextFloat() * 1.2f;
            m.size = 0.008f + random.nextInt(3) * 0.006f;
            m.color = DUST[random.nextInt(DUST.length)];
            dust.add(m);
        }
        for (Mote m : dust) {
            m.age += dt;
            m.at = m.at.add(m.go.scale(dt));
        }
        dust.removeIf(m -> m.age > m.life);
    }

    private double gauss(double wide) {
        return random.nextGaussian() * wide;
    }

    void motes(Camera camera) {
        motes(camera.getPosition(), new Vector3f(camera.getLeftVector()), new Vector3f(camera.getUpVector()));
    }

    void motes(Vec3 eye, Vector3f side, Vector3f up) {
        if (dust.isEmpty()) return;
        BufferBuilder b = begin(true);
        for (Mote m : dust) {
            float part = m.age / m.life, a = Math.min(1, (1 - part) * 1.8f) * Math.min(1, m.age * 9);
            Vec3 p = m.at.subtract(eye);
            if (p.lengthSqr() < 0.8) continue; // right before the eyes it would be a large square
            quad(b, p.toVector3f(), side, up, grain * m.size * (1.2f - part * 0.5f), (int) (a * 255) << 24 | m.color);
        }
        end(b);
    }

    void clear() {
        dust.clear();
    }

    static BufferBuilder begin(boolean depth) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        if (depth) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    static void quad(BufferBuilder b, Vector3f at, Vector3f side, Vector3f up, float r, int argb) {
        Matrix4f none = new Matrix4f();
        for (int[] k : new int[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            Vector3f p = new Vector3f(side)
                    .mul(k[0] * r)
                    .add(new Vector3f(up).mul(k[1] * r))
                    .add(at);
            b.addVertex(none, p.x, p.y, p.z).setColor(argb);
        }
    }

    static void end(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
