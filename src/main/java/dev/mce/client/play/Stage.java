package dev.mce.client.play;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * The size at which a painted place is shown (D158). The size of the interface in the settings may leave only 480 x 270
 * dots, and half of a picture would be cut off. So a dot of the picture is as many dots of the screen as let at least
 * 640 x 360 of it be seen, always a whole number.
 *
 * @param scale from the picture to the coordinates of the interface
 */
record Stage(float scale, int wide, int high) {
    static final int LEAST_WIDE = 640, LEAST_HIGH = 360, WIDE = 960, HIGH = 540;

    static Stage now() {
        var window = Minecraft.getInstance().getWindow();
        return of(window.getWidth(), window.getHeight(), window.getGuiScale());
    }

    static Stage of(int width, int height, double gui) {
        float dot = Math.max(1, Math.min(width / LEAST_WIDE, height / LEAST_HIGH));
        // a very wide window would show where the picture ends: then the dots are larger, as long as enough of it is seen
        float all = Math.max(width / (float) WIDE, height / (float) HIGH);
        if (all > dot) dot = Math.max(dot, Math.min(all, height / (float) LEAST_HIGH));
        return new Stage((float) (dot / gui), Mth.ceil(width / dot - 1e-3f), Mth.ceil(height / dot - 1e-3f));
    }

    /** From the coordinates of the interface to the picture. */
    double of(double at) {
        return at / scale;
    }

    /** A scissor does not know about the pose. */
    void only(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.enableScissor(Mth.floor(x0 * scale), Mth.floor(y0 * scale), Mth.ceil(x1 * scale), Mth.ceil(y1 * scale));
    }
}
