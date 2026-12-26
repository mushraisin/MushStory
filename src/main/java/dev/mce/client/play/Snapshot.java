package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
import java.util.Arrays;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

/** A small picture of what is on the screen (D107, D108). */
public final class Snapshot {
    private Snapshot() {}

    /**
     * The middle of the screen in so many dots, with fewer colours.
     *
     * @param ink the alpha tells where things end, and a dark picture is made brighter
     */
    public static NativeImage take(RenderTarget from, int wide, int tall, boolean ink) {
        NativeImage out = new NativeImage(wide, tall, false);
        double k = Math.min(from.width / (double) wide, from.height / (double) tall);
        double x0 = (from.width - wide * k) / 2, y0 = (from.height - tall * k) / 2;
        float[] alpha = ink ? ink(from, wide, tall, k, x0, y0) : null;
        float[][] all = new float[wide * tall][3];
        try (NativeImage image = new NativeImage(from.width, from.height, false)) {
            RenderSystem.bindTexture(from.getColorTextureId());
            image.downloadTexture(0, true);
            for (int y = 0; y < tall; y++)
                for (int x = 0; x < wide; x++) {
                    float[] c = all[y * wide + x];
                    for (int j = 0; j < 4; j++)
                        for (int i = 0; i < 4; i++) {
                            int px = (int) Math.min(from.width - 1, x0 + (x + (i + 0.5) / 4) * k);
                            int py = (int) Math.min(from.height - 1, y0 + (y + (j + 0.5) / 4) * k);
                            int p = image.getPixelRGBA(px, from.height - 1 - py);
                            c[0] += (p & 255) / 16f;
                            c[1] += (p >> 8 & 255) / 16f;
                            c[2] += (p >> 16 & 255) / 16f;
                        }
                }
        }
        float more = ink ? brighter(all) : 1;
        for (int i = 0; i < all.length; i++) {
            int a = alpha == null ? 255 : 255 - Math.round(alpha[i] * 15) * 17;
            float[] c = all[i];
            out.setPixelRGBA(
                    i % wide, i / wide, a << 24 | few(c[2] * more) << 16 | few(c[1] * more) << 8 | few(c[0] * more));
        }
        return out;
    }

    private static int few(float c) {
        return Math.round(Math.min(255, c) / 255 * 31) * 255 / 31;
    }

    private static float brighter(float[][] all) {
        double[] light = new double[all.length];
        for (int i = 0; i < all.length; i++) light[i] = all[i][0] * 0.3 + all[i][1] * 0.59 + all[i][2] * 0.11;
        Arrays.sort(light);
        return (float) Math.clamp(225 / Math.max(1, light[(int) (light.length * 0.9)]), 1, 3);
    }

    /** On a flat side the depth goes on evenly; where it bends or jumps there is an edge. */
    private static float[] ink(RenderTarget from, int wide, int tall, double k, double x0, double y0) {
        FloatBuffer depth = MemoryUtil.memAllocFloat(from.width * from.height);
        float[] d = new float[wide * tall], out = new float[wide * tall];
        try {
            RenderSystem.bindTexture(from.getDepthTextureId());
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, depth);
            for (int y = 0; y < tall; y++)
                for (int x = 0; x < wide; x++) {
                    int px = (int) Math.min(from.width - 1, x0 + (x + 0.5) * k);
                    int py = (int) Math.min(from.height - 1, y0 + (y + 0.5) * k);
                    d[y * wide + x] = 1 - depth.get((from.height - 1 - py) * from.width + px); // 1 / distance
                }
        } finally {
            MemoryUtil.memFree(depth);
        }
        for (int y = 1; y < tall - 1; y++)
            for (int x = 1; x < wide - 1; x++) {
                int i = y * wide + x;
                float bend = Math.max(bend(d[i - 1], d[i], d[i + 1]), bend(d[i - wide], d[i], d[i + wide]));
                float t = Math.clamp((bend - 0.02f) / 0.05f, 0, 1);
                out[i] = t * t * (3 - 2 * t);
            }
        return out;
    }

    /** Only the nearer side of a jump gets the line, so it is one dot wide. */
    private static float bend(float a, float b, float c) {
        float most = Math.max(a, Math.max(b, c));
        if (most < 1e-6f) return 0;
        return (2 * b - a - c) / most;
    }
}
