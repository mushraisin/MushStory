package dev.mce.client.ui;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * A scene painted in pixels over the whole window (D87). It is 180 pixels high, its middle is at x 0, and it goes on to
 * both sides as far as the window does. The pictures are made by {@code tools/make_riddle_art.py}.
 */
public final class Painted {
    public static final int TALL = 180;

    private final GuiGraphics g;
    private final String dir;
    /** How far the window goes to each side. */
    public final int half;

    private Painted(GuiGraphics g, String dir, int half) {
        this.g = g;
        this.dir = dir;
        this.half = half;
    }

    /** Units of the window to a pixel of the scene. */
    public static float zoom(int height) {
        return Math.max(height / (float) TALL, 0.5f);
    }

    /** {@link #end} after it. */
    public static Painted begin(GuiGraphics g, String dir, int width, int height) {
        g.fill(0, 0, width, height, 0xFF0A080A);
        return over(g, dir, width, height);
    }

    /** Over what is there already. */
    public static Painted over(GuiGraphics g, String dir, int width, int height) {
        float k = zoom(height);
        g.pose().pushPose();
        g.pose().translate(width / 2f, 0, 0);
        g.pose().scale(k, k, 1);
        RenderSystem.enableBlend();
        return new Painted(g, dir, Mth.ceil(width / 2f / k) + 1);
    }

    /** One picture in units of the window. */
    public static void icon(GuiGraphics g, String name, int x, int y, int w, int h, float alpha) {
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blit(ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/" + name + ".png"), x, y, 0, 0, w, h, w, h);
        g.setColor(1, 1, 1, 1);
    }

    public void end() {
        g.pose().popPose();
    }

    private ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(
                "mce", "textures/gui/" + (name.indexOf('/') < 0 ? dir + "/" + name : name) + ".png");
    }

    /** What the next pictures are multiplied with. */
    public void light(float r, float gr, float b, float a) {
        RenderSystem.enableBlend(); // what is drawn in between may turn it off
        g.setColor(r, gr, b, a);
    }

    public void plain() {
        light(1, 1, 1, 1);
    }

    /** Rows of a block of the game. */
    public void wall(String block, int y0, int y1, float bright) {
        ResourceLocation t = ResourceLocation.withDefaultNamespace("textures/block/" + block + ".png");
        int n = half / 16 + 1;
        light(bright, bright, bright, 1);
        for (int y = y0; y < y1; y += 16)
            for (int x = -n * 16; x < n * 16; x += 16) g.blit(t, x, y, 0, 0, 16, Math.min(16, y1 - y), 16, 16);
        plain();
    }

    /** Boards of the game, set upright, each a little lighter or darker than the next. */
    public void boards(String block, int wide) {
        ResourceLocation t = ResourceLocation.withDefaultNamespace("textures/block/" + block + ".png");
        for (int i = -half / wide - 1; i <= half / wide; i++) {
            float light = 0.86f + 0.12f * Mth.sin(i * 2.4f);
            light(light, light, light, 1);
            for (int y = -(i & 1) * 9; y < TALL; y += 16) {
                g.pose().pushPose();
                g.pose().translate(i * wide, y + 16, 0);
                g.pose().mulPose(Axis.ZN.rotationDegrees(90));
                g.blit(t, 0, 0, 0, (i & 1) * 4, 16, wide, 16, 16);
                g.pose().popPose();
            }
            plain();
            g.fill(i * wide, 0, i * wide + 1, TALL, 0xFF0C0603);
            g.fill(i * wide + 1, 0, i * wide + 2, TALL, 0x30FFC890);
            g.fill(i * wide + wide - 2, 0, i * wide + wide, TALL, 0x50000000);
        }
    }

    /** A picture with its left upper corner at x, y; {@code deep} is how far its shadow falls. */
    public void put(String name, int x, int y, int w, int h, int deep) {
        turned(name, 0, 0, x, y, w, h, 0, deep);
    }

    /** A picture turned around the point cx, cy; x and y are counted from there. */
    public void turned(String name, float cx, float cy, int x, int y, int w, int h, float turn, int deep) {
        for (int i = deep > 0 ? 0 : 1; i < 2; i++) {
            g.pose().pushPose();
            g.pose().translate(cx + (i == 0 ? deep * 0.6f : 0), cy + (i == 0 ? deep : 0), 0);
            if (turn != 0) g.pose().mulPose(Axis.ZP.rotationDegrees(turn));
            if (i == 0) light(0, 0, 0, 0.5f);
            else plain();
            g.blit(id(name), x, y, 0, 0, w, h, w, h);
            g.pose().popPose();
        }
    }

    /** A picture turned over, left to right. */
    public void mirrored(String name, int x, int y, int w, int h) {
        plain();
        g.blit(id(name), x, y, w, h, w, 0, -w, h, w, h);
    }

    /** A picture again and again from x0, y0 on. */
    public void tiled(String name, int x0, int y0, int x1, int y1, int w, int h) {
        for (int y = y0; y < y1; y += h)
            for (int x = x0; x < x1; x += w)
                g.blit(id(name), x, y, 0, 0, Math.min(w, x1 - x), Math.min(h, y1 - y), w, h);
    }

    /** A part of a picture. */
    public void part(String name, int x, int y, int u, int v, int w, int h, int wide, int tall) {
        plain();
        g.blit(id(name), x, y, u, v, w, h, wide, tall);
    }

    /** Light added to what is there. */
    public void glow(float x, float y, float rx, float ry, int color, float alpha) {
        if (alpha <= 0.004f) return;
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        light((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, Math.min(1, alpha));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(rx / 32, ry / 32, 1);
        g.blit(id("light/glow"), -32, -32, 0, 0, 64, 64, 64, 64);
        g.pose().popPose();
        plain();
        RenderSystem.defaultBlendFunc();
    }

    /** Everything far from x, y gets dark; the edges of the window are never lighter than the picture. */
    public void dark(float x, float y, float strength) {
        int rx = half + (int) Math.abs(x) + 40, ry = 200;
        light(1, 1, 1, Math.min(1, strength));
        g.blit(id("light/dark"), (int) x - rx, (int) y - ry, rx * 2, ry * 2, 0, 0, 128, 128, 128, 128);
        plain();
    }

    /** How bright a fire burns just now, around 1. */
    public static float fire(float time, int which) {
        return 1
                - 0.06f * Mth.sin(time * 0.37f + which * 2) * Mth.sin(time * 0.13f + which)
                - 0.035f * Mth.sin(time * 0.9f + which * 5);
    }
}
