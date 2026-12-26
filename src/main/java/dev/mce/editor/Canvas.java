package dev.mce.editor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** A surface that can be dragged around and zoomed: between places on the screen and on it. */
final class Canvas {
    private static final float OUT = 0.3f, IN = 2;
    private double panX, panY;
    private float zoom = 1;

    double x(double mx) {
        return (mx - panX) / zoom;
    }

    double y(double my) {
        return (my - panY) / zoom;
    }

    /** Moves what is on it by so much of its own units. */
    void shift(double x) {
        panX += x * zoom;
    }

    void drag(double dx, double dy) {
        panX += dx;
        panY += dy;
    }

    /** Zooms by a step, the place under the mouse stays under it. */
    void zoom(double mx, double my, boolean in) {
        double x = x(mx), y = y(my);
        zoom = Mth.clamp(zoom * (in ? 1.15f : 1 / 1.15f), OUT, IN);
        panX = mx - x * zoom;
        panY = my - y * zoom;
    }

    /** Puts a place of the canvas at a place of the screen. */
    void show(double x, double y, double mx, double my, float zoom) {
        this.zoom = Mth.clamp(zoom, OUT, IN);
        panX = mx - x * this.zoom;
        panY = my - y * this.zoom;
    }

    /** Draws something in canvas units between two heights of the screen, over dots that move with it. */
    void draw(GuiGraphics g, int top, int bottom, Runnable what) {
        int width = g.guiWidth();
        g.enableScissor(0, top, width, bottom);
        double step = 40 * zoom;
        if (step >= 14) {
            g.drawManaged(() -> {
                for (double x = panX - Math.floor(panX / step) * step; x < width; x += step)
                    for (double y = panY - Math.floor(panY / step) * step; y < bottom; y += step)
                        g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, 0x30FFFFFF);
            });
        }
        g.pose().pushPose();
        g.pose().translate(panX, panY, 0);
        g.pose().scale(zoom, zoom, 1);
        what.run();
        g.pose().popPose();
        g.disableScissor();
    }
}
