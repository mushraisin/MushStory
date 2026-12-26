package dev.mce.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.MceServices;
import dev.mce.core.Look;
import net.minecraft.client.gui.GuiGraphics;

/** Draws a part of a window with a picture of the look, when it has one (D70). */
public final class Slices {
    private Slices() {}

    /** @return false when there is no picture and it has to be drawn in code */
    public static boolean draw(GuiGraphics g, String piece, int x0, int y0, int x1, int y1, float alpha) {
        Look.Slice s = MceServices.look().slice(piece);
        if (s == null || x1 <= x0 || y1 <= y0) return s != null;
        int size = Math.min(s.size(), Math.min(x1 - x0, y1 - y0) / 2), c = s.corner();
        int[] xs = {x0, x0 + size, x1 - size, x1}, ys = {y0, y0 + size, y1 - size, y1};
        int[] us = {0, c, s.width() - c, s.width()}, vs = {0, c, s.height() - c, s.height()};
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        for (int i = 0; i < 3; i++)
            for (int k = 0; k < 3; k++) {
                int w = xs[i + 1] - xs[i], h = ys[k + 1] - ys[k], uw = us[i + 1] - us[i], vh = vs[k + 1] - vs[k];
                if (w <= 0 || h <= 0 || uw <= 0 || vh <= 0) continue;
                g.blit(s.texture(), xs[i], ys[k], w, h, us[i], vs[k], uw, vh, s.width(), s.height());
            }
        g.setColor(1, 1, 1, 1);
        return true;
    }
}
