package dev.mce.client.ui;

import dev.mce.MceServices;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Round and slanting things of the game part, drawn dot by dot like all the rest of it (D92). */
public final class Dots {
    private Dots() {}

    /** A disc of whole dots. */
    public static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        ring(g, cx, cy, r / 2, r, 0, 360, color);
    }

    /**
     * A piece of a ring of whole dots; a thick one is darker at its inner side.
     *
     * @param r from the middle to the middle of the line
     * @param from degrees clockwise from up
     */
    public static void ring(GuiGraphics g, float cx, float cy, float r, float w, float from, float to, int color) {
        if (color >>> 24 > 24) // a faint light may go over an edge
        Bounds.box(g, "ring", cx - r - w / 2, cy - r - w / 2, cx + r + w / 2, cy + r + w / 2);
        if (to - from < 0.01f || color >>> 24 == 0) return;
        float x = Math.round(cx * 2) / 2f, y = Math.round(cy * 2) / 2f; // so that both sides are the same
        g.drawManaged(() -> rows(g, x, y, r, w, from, to, color));
    }

    private static void rows(GuiGraphics g, float cx, float cy, float r, float w, float from, float to, int color) {
        // a little less, or single dots stick out above, below and at the sides
        float in = Math.max(0, r - w / 2), out = r + w / 2 - 0.08f, low = in > 2 && w >= 2 ? in + 1 : 0;
        boolean open = to - from < 359.9f;
        int dark = Ui.mix(color, 0x200818, 0.38f) & 0xFFFFFF | color & 0xFF000000;
        for (int y = Mth.floor(cy - out); y < cy + out; y++) {
            float dy = y + 0.5f - cy;
            int start = 0, now = 0, x = Mth.floor(cx - out), end = Mth.ceil(cx + out);
            for (; x <= end; x++) {
                float dx = x + 0.5f - cx, far = Mth.sqrt(dx * dx + dy * dy);
                boolean on = x < end && far <= out && (far >= in || in == 0);
                if (on && open) {
                    float a = (float) Math.toDegrees(Math.atan2(dx, -dy)) - from;
                    on = Mth.positiveModulo(a, 360) <= to - from;
                }
                int c = !on ? 0 : far < low ? dark : color;
                if (c == now) continue;
                if (now != 0) g.fill(start, y, x, y + 1, now);
                start = x;
                now = c;
            }
        }
    }

    /** Four corners around what is aimed at, {@code r} from its middle. */
    public static void corners(GuiGraphics g, int cx, int cy, int r, int color, float alpha) {
        for (int k = 0; k < 2; k++) { // the shadow first
            int c = Ui.fade(k == 0 ? Game.edge() : color, alpha), o = 1 - k;
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sy = -1; sy <= 1; sy += 2) {
                    int x = cx + sx * r, y = cy + sy * r, x2 = x - sx * 3, y2 = y - sy * 3;
                    g.fill(Math.min(x, x2) + o, y + o, Math.max(x, x2) + 1 + o, y + 1 + o, c);
                    g.fill(x + o, Math.min(y, y2) + o, x + 1 + o, Math.max(y, y2) + 1 + o, c);
                }
        }
    }

    /** An arrow around the middle dot {@code x, y}; dots cannot be turned, so there are eight of them. */
    public static void pointer(GuiGraphics g, int x, int y, float turn, float alpha) {
        int way = Math.floorMod(Math.round(turn / 45), 8);
        String name = "pointer_" + way;
        if (!Layers.draw(g, MceServices.look().style(), name, x - 6, y - 6, x + 7, y + 7, alpha))
            Game.sprite(g, name, x - 6, y - 6, 13, 13, alpha);
    }
}
