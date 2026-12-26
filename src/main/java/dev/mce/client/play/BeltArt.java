package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.MceServices;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Pictures of the belt, painted by {@code tools/make_belt.py}. A style of the windows may have own ones for the metal
 * and the pockets, in a folder with its name.
 */
final class BeltArt {
    private static final String FOLDER = "textures/gui/belt/";
    private static final Map<String, ResourceLocation> FILES = new HashMap<>();

    private BeltArt() {}

    private static ResourceLocation file(String name) {
        return FILES.computeIfAbsent(name, n -> ResourceLocation.fromNamespaceAndPath("mce", FOLDER + n + ".png"));
    }

    /** The folder of the style that is worn, or nothing when it has no pictures of its own. */
    static String style() {
        String s = MceServices.look().style().id();
        return !s.isEmpty()
                        && Minecraft.getInstance()
                                .getResourceManager()
                                .getResource(file(s + "/rail"))
                                .isPresent()
                ? s + "/"
                : "";
    }

    static void styled(GuiGraphics g, String name, int x, int y, int w, int h) {
        pic(g, style() + name, x, y, w, h);
    }

    static void pic(GuiGraphics g, String name, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        blit(g, name, x, y, 0, 0, w, h, w, h);
    }

    static void blit(GuiGraphics g, String name, int x, int y, int u, int v, int w, int h, int width, int height) {
        g.blit(file(name), x, y, u, v, w, h, width, height);
    }

    /** A thin rod of the same metal; the rail has its colours in the rows 1, 2, 5 and 6. */
    static void link(GuiGraphics g, int x0, int x1, int y) {
        String s = style() + "rail";
        RenderSystem.enableBlend();
        for (int x = x0; x < x1; x += 21)
            for (int i = 0; i < 4; i++)
                blit(g, s, x, y + 1 + i, 4, i < 2 ? i + 1 : i + 3, Math.min(21, x1 - x), 1, 29, 8);
        blit(g, s, x0 - 1, y + 2, 1, 2, 1, 2, 29, 8);
    }

    /** @param from where its ends begin and {@code to} end */
    static void rail(GuiGraphics g, int from, int to, int y) {
        String s = style() + "rail";
        RenderSystem.enableBlend();
        blit(g, s, from - 4, y - 1, 0, 0, 4, 8, 29, 8);
        for (int x = from; x < to; x += 21) blit(g, s, x, y - 1, 4, 0, Math.min(21, to - x), 8, 29, 8);
        blit(g, s, to, y - 1, 25, 0, 4, 8, 29, 8);
    }

    static void glow(GuiGraphics g, String name, int cx, int cy, int size, int color, float alpha) {
        RenderSystem.enableBlend();
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha);
        blit(g, name, cx - size / 2, cy - size / 2, 0, 0, size, size, size, size);
        g.setColor(1, 1, 1, 1);
    }
}
