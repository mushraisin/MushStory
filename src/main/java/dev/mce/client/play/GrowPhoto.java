package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;

/** A memory as a photo that lies on the table (D129). */
final class GrowPhoto {
    static final int WIDE = 48, TALL = 27;

    private GrowPhoto() {}

    /** A picture on paper; its lower edge says what the memory is about. */
    static void draw(GuiGraphics g, GrowLook all, GrowLook.Memory m, int x, int y, boolean lit, float alpha) {
        int c = all.color(m.kind), paper = lit ? 0xFFF6EBD2 : 0xFFB9AC98, w = WIDE + 6, h = TALL + 14;
        int px = x - 3, py = y - 3;
        g.fill(px + 2, py + 3, px + w + 3, py + h + 3, Ui.fade(0x90000000, alpha));
        g.fill(px, py, px + w, py + h, Ui.fade(paper, alpha));
        g.fill(px, py, px + w, py + 1, Ui.fade(lit ? 0xFFFFFFFF : 0xFFD6CAB4, alpha));
        g.fill(px, py + h - 1, px + w, py + h, Ui.fade(0xFF6C5F58, alpha));
        g.fill(px + w - 1, py + 1, px + w, py + h, Ui.fade(0xFF887A6E, alpha));
        g.fill(x - 1, y - 1, x + WIDE + 1, y + TALL + 1, Ui.fade(0xFF241C24, alpha));
        g.fill(x, y, x + WIDE, y + TALL, Ui.fade(0xFF000000 | GlassPaint.tone(c, 0.3), alpha));
        if (m.texture != null) {
            RenderSystem.enableBlend();
            float k = lit ? 1 : 0.8f, old = (float) (0.45 + 0.55 * m.fresh()); // an old photo loses its colours
            g.setColor(k, k * (0.75f + 0.25f * old), k * old, alpha);
            g.blit(m.texture, x, y, WIDE, TALL, 0, 0, 1, 1, 1, 1);
            g.setColor(1, 1, 1, 1);
        }
        int from = x + 11, to = x + WIDE - 1; // how much of it is left
        g.fill(from, y + TALL + 5, to, y + TALL + 7, Ui.fade(0xFF8D8072, alpha));
        g.fill(
                from,
                y + TALL + 5,
                from + (int) Math.ceil((to - from) * m.left),
                y + TALL + 7,
                Ui.fade(0xFF000000 | GlassPaint.shade(c, lit ? 1 : 0.8), alpha));
        if (alpha <= 0.5f) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 10);
        GrowCard.sign(g, all.kind(m.kind), x, y + TALL + 2);
        g.pose().popPose();
    }
}
