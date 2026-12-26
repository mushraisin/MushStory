package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Sand, snow or ash that the wind carries past (D135): sheets that stand in the world along the wind and stream by. */
final class Gusts {
    /** Blocks between two sheets, and how far they reach to both ends. */
    private static final double GAP = 2.6;

    private static final int EACH = 4, HALF = 20, PART = 5, HIGH = 9;

    private Gusts() {}

    /**
     * @param wind where it blows to, in radians
     * @param speed blocks in a tick
     * @param light how bright the day is
     */
    static void draw(String kind, Vec3 eye, double wind, double speed, double time, float alpha, float light) {
        if (alpha < 0.02f) return;
        double x = Math.cos(wind), z = Math.sin(wind);
        double along = eye.x * x + eye.z * z, aside = eye.z * x - eye.x * z;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(
                0, ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/disaster/" + kind + ".png"));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        BufferBuilder b =
                Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        long first = Math.round(aside / GAP);
        for (int far = EACH; far >= 0; far--) // those behind come first
        for (int side = -1; side <= 1; side += 2) {
                if (far == 0 && side > 0) continue;
                sheet(b, first + (long) side * far, eye, x, z, along, aside, speed, time, alpha, light);
            }
        var built = b.build();
        if (built != null) BufferUploader.drawWithShader(built);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void sheet(
            BufferBuilder b,
            long n,
            Vec3 eye,
            double x,
            double z,
            double along,
            double aside,
            double speed,
            double time,
            float alpha,
            float light) {
        double off = n * GAP + 0.7 * Math.sin(n * 12.9) - aside;
        double near = Math.abs(off);
        float much = alpha * (float) (Mth.clamp((near - 0.35) / 1.2, 0, 1) * Mth.clamp(1.25 - near / 13, 0, 1));
        if (much < 0.02f) return;
        double shift = time * speed * (0.85 + 0.3 * Relief.noise((int) n, 7)) + n * 5.3;
        double rise = n * 3.1 + 0.4 * Math.sin(time * 0.03 + n);
        int c = (int) (255 * light);
        for (int k = -HALF; k < HALF; k += PART) {
            float a0 = much * end(k), a1 = much * end(k + PART);
            float u0 = (float) ((along + k - shift) / 16 % 4096), u1 = u0 + PART / 16f;
            float v0 = (float) (-(eye.y - HIGH + rise) / 8 % 4096), v1 = v0 - HIGH * 2 / 8f;
            float x0 = (float) (k * x - off * z), z0 = (float) (k * z + off * x);
            float x1 = (float) ((k + PART) * x - off * z), z1 = (float) ((k + PART) * z + off * x);
            b.addVertex(x0, -HIGH, z0).setUv(u0, v0).setColor(c, c, c, (int) (255 * a0));
            b.addVertex(x1, -HIGH, z1).setUv(u1, v0).setColor(c, c, c, (int) (255 * a1));
            b.addVertex(x1, HIGH, z1).setUv(u1, v1).setColor(c, c, c, (int) (255 * a1));
            b.addVertex(x0, HIGH, z0).setUv(u0, v1).setColor(c, c, c, (int) (255 * a0));
        }
    }

    private static float end(int k) {
        return Mth.clamp(1.3f - Math.abs(k) / (float) HALF * 1.3f, 0, 1);
    }
}
