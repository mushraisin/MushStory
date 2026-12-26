package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Draws things in the light of a place: brighter on the side of the lamp, each picture in one go. */
final class LitPaint {
    private static final int CELL = 24;

    /** Knows the light at every dot of its picture. */
    interface Place {
        /** 0-1 for each colour; {@code power} is how bright the lamps are just now. */
        void light(float x, float y, float power, float[] out);
    }

    private final Place place;
    private final float power;
    private final float[] c = new float[3];

    LitPaint(Place place, float power) {
        this.place = place;
        this.power = power;
    }

    /** How a flame lives, a little under 1. */
    static float flame(float time) {
        float fast = Mth.sin(time * 0.43f) * Mth.sin(time * 0.17f), slow = Mth.sin(time * 0.071f + 1);
        return 0.93f + 0.05f * fast + 0.02f * slow;
    }

    /** The light at a dot of the picture, never darker than {@code least}. */
    float[] at(float x, float y, float least) {
        place.light(x, y, power, c);
        for (int i = 0; i < 3; i++) c[i] = Math.max(least, c[i]);
        return c;
    }

    /** A colour in that light, for words. */
    int tint(int color, float x, float y, float least) {
        float[] l = at(x, y, least);
        return FastColor.ARGB32.color(
                color >>> 24,
                (int) ((color >> 16 & 255) * l[0]),
                (int) ((color >> 8 & 255) * l[1]),
                (int) ((color & 255) * l[2]));
    }

    /** A picture with its shadow; {@code deep} is how far it stands off. */
    void sprite(GuiGraphics g, ResourceLocation what, float x, float y, int w, int h, int deep, float alpha) {
        if (deep > 0) {
            BufferBuilder b = begin(what);
            quad(b, g.pose().last().pose(), x + deep * 0.6f, y + deep, w, h, 0, 0, 1, 1, false, 0.5f * alpha);
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        part(g, what, x, y, w, h, 0, 1, alpha);
    }

    /** Only the columns from u0 to u1 of it, 0-1. */
    void part(GuiGraphics g, ResourceLocation what, float x, float y, int w, int h, float u0, float u1, float alpha) {
        BufferBuilder b = begin(what);
        Matrix4f m = g.pose().last().pose();
        for (int j = 0; j < h; j += CELL)
            for (int i = 0; i < w; i += CELL) {
                int cw = Math.min(CELL, w - i), ch = Math.min(CELL, h - j);
                float a = Mth.lerp(i / (float) w, u0, u1), z = Mth.lerp((i + cw) / (float) w, u0, u1);
                quad(b, m, x + i, y + j, cw, ch, a, j / (float) h, z, (j + ch) / (float) h, true, alpha);
            }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** A strip of any length out of a long one: its two ends. */
    void strip(GuiGraphics g, ResourceLocation what, int x, int y, int w, int h, int whole, int deep, float alpha) {
        int a = w / 2, b = w - a;
        if (deep > 0) {
            BufferBuilder q = begin(what);
            Matrix4f m = g.pose().last().pose();
            quad(q, m, x + 1, y + deep, a, h, 0, 0, a / (float) whole, 1, false, 0.45f * alpha);
            quad(q, m, x + 1 + a, y + deep, b, h, 1 - b / (float) whole, 0, 1, 1, false, 0.45f * alpha);
            BufferUploader.drawWithShader(q.buildOrThrow());
        }
        part(g, what, x, y, a, h, 0, a / (float) whole, alpha);
        part(g, what, x + a, y, b, h, 1 - b / (float) whole, 1, alpha);
    }

    private static BufferBuilder begin(ResourceLocation what) {
        RenderSystem.setShaderTexture(0, what);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private void quad(
            BufferBuilder b,
            Matrix4f m,
            float x,
            float y,
            int w,
            int h,
            float u0,
            float v0,
            float u1,
            float v1,
            boolean lit,
            float alpha) {
        b.addVertex(m, x, y, 0).setUv(u0, v0).setColor(corner(x, y, lit, alpha));
        b.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(corner(x, y + h, lit, alpha));
        b.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(corner(x + w, y + h, lit, alpha));
        b.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(corner(x + w, y, lit, alpha));
    }

    private int corner(float x, float y, boolean lit, float alpha) {
        if (!lit) return FastColor.ARGB32.colorFromFloat(alpha, 0, 0, 0);
        place.light(x, y, power, c);
        return FastColor.ARGB32.colorFromFloat(alpha, c[0], c[1], c[2]);
    }
}
