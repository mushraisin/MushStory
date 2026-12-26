package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Darkness that creeps in from the edges of the screen in large dots (D94). */
final class Dread {
    /** How large a dot is, in units of the GUI. */
    private static final int DOT = 3;

    private static final int STEPS = 5;
    private static final int[] ORDER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("mce", "dread");

    private DynamicTexture picture;
    private int wide, tall;

    /** @param much 0 to 1; @param age in ticks */
    void paint(GuiGraphics g, float much, int age) {
        int w = Mth.positiveCeilDiv(g.guiWidth(), DOT), h = Mth.positiveCeilDiv(g.guiHeight(), DOT);
        if (picture == null || w != wide || h != tall) {
            gone();
            picture = new DynamicTexture(w, h, true);
            Minecraft.getInstance().getTextureManager().register(ID, picture);
            wide = w;
            tall = h;
        }
        NativeImage to = picture.getPixels();
        float time = age * 0.035f, open = 1.22f - 0.72f * much;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                float ax = Math.abs(x * 2f / (w - 1) - 1), ay = Math.abs(y * 2f / (h - 1) - 1);
                float far = (float) Math.cbrt(ax * ax * ax + ay * ay * ay);
                // fingers: the dark grows towards the middle in some places more than in others
                float n = noise(x * 0.11f, y * 0.11f, time) * 0.65f
                        + noise(x * 0.27f + 40, y * 0.27f, time * 1.7f) * 0.35f;
                float dark = Mth.clamp((far + (n - 0.5f) * 0.55f - open) / 0.5f, 0, 1) * STEPS;
                int step = (int) dark;
                if ((dark - step) * 16 > ORDER[(y & 3) * 4 + (x & 3)] + 0.5f) step++;
                int a = (int) (step * 236 / STEPS * bare(g, x * DOT, y * DOT));
                to.setPixelRGBA(x, y, a << 24 | 0x0C0506);
            }
        picture.upload();
    }

    /** Health, food and what is in the hands stay readable. */
    private static float bare(GuiGraphics g, int x, int y) {
        float side = (Math.abs(x - g.guiWidth() / 2f) - 95) / 40, up = (g.guiHeight() - 42 - y) / 24f;
        return Mth.clamp(Math.max(side, up), 0.15f, 1);
    }

    void draw(GuiGraphics g) {
        if (picture == null) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(ID, 0, 0, wide * DOT, tall * DOT, 0, 0, wide, tall, wide, tall);
        RenderSystem.disableBlend();
    }

    void gone() {
        if (picture != null) Minecraft.getInstance().getTextureManager().release(ID);
        picture = null;
    }

    /** Smooth noise that also changes with time, 0 to 1. */
    private static float noise(float x, float y, float t) {
        int k = Mth.floor(t);
        return Mth.lerp(ease(t - k), flat(x, y, k), flat(x, y, k + 1));
    }

    private static float flat(float x, float y, int k) {
        int i = Mth.floor(x), j = Mth.floor(y);
        float u = ease(x - i), v = ease(y - j);
        return Mth.lerp(
                v, Mth.lerp(u, dot(i, j, k), dot(i + 1, j, k)), Mth.lerp(u, dot(i, j + 1, k), dot(i + 1, j + 1, k)));
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float dot(int x, int y, int k) {
        int n = x * 374761393 + y * 668265263 + k * 1274126177;
        n = (n ^ n >>> 13) * 1103515245;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535f;
    }
}
