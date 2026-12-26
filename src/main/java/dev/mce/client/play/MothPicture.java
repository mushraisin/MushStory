package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** The moth where it is too small for its model: seen from the side, its wings beat. */
final class MothPicture {
    private static final ResourceLocation MOTH =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/far/moth_fly.png");
    private static final int W = 30, H = 26;

    private MothPicture() {}

    /** @param x, y its middle; @param glow how far its light goes */
    static void draw(GuiGraphics g, double x, double y, boolean right, float alpha, int glow) {
        if (alpha < 0.02f) return;
        int beat = (int) (HeroFigure.ticks() / 2.2) % 4, frame = beat == 3 ? 1 : beat;
        if (glow > 0) FarLook.glow(g, (int) x, (int) y, glow, 0xFF5C9CF0, alpha * 0.7f);
        g.pose().pushPose();
        g.pose().translate(Math.round(x), Math.round(y), 0);
        g.setColor(1, 1, 1, alpha);
        RenderSystem.enableBlend();
        g.blit(MOTH, -W / 2, -H / 2, W, H, right ? 0 : W, frame * H, right ? W : -W, H, W, H * 3);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }
}
