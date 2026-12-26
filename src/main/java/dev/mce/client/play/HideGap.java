package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The inside of any block with a gap to look through, painted with the picture of the block itself (D110). */
final class HideGap {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("mce", "hide_gap");
    /** In dots of the picture; it is larger than the screen, as it moves when the player turns. */
    private static final int WIDE = 192, TALL = 112, HIGH = 11;

    private DynamicTexture picture;

    void of(BlockPos block) {
        close();
        Minecraft mc = Minecraft.getInstance();
        var state = mc.level.getBlockState(block);
        TextureAtlasSprite s = mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
        NativeImage from = s.contents().getOriginalImage();
        int size = s.contents().width();
        NativeImage to = new NativeImage(WIDE, TALL, true);
        for (int y = 0; y < TALL; y++)
            for (int x = 0; x < WIDE; x++) {
                int c = from.getPixelRGBA(Math.floorMod(x, 16) * size / 16, Math.floorMod(y + 3, 16) * size / 16);
                int off = Math.max(gap(x, y), 0);
                if (off == 0) continue; // through this the world is seen
                // light falls on the edges of the gap: more on the one below
                boolean below = y > TALL / 2;
                float light = off == 1 ? below ? 0.62f : 0.2f : off < 4 ? below ? 0.3f : 0.13f : 0.12f;
                light *= 1 - 0.35f * Math.min(1, Math.abs(y - TALL / 2f) / (TALL / 2f));
                int r = (int) ((c & 255) * light * 0.86f), g = (int) ((c >> 8 & 255) * light * 0.93f);
                int b = (int) ((c >> 16 & 255) * light);
                to.setPixelRGBA(x, y, 0xFF000000 | b << 16 | g << 8 | r);
            }
        picture = new DynamicTexture(to);
        mc.getTextureManager().register(ID, picture);
    }

    /** How far a dot is from the gap, 0 in it. */
    private static int gap(int x, int y) {
        int cx = WIDE / 2, cy = TALL / 2, bend = (x * 7 + (x >> 2) * 3) % 5 == 0 ? 1 : 0;
        int dy = Math.abs(y - cy) - HIGH + bend, dx = Math.abs(x - cx) - 62;
        return Math.max(dx, dy) + 1;
    }

    void draw(GuiGraphics g, float yaw, float pitch, float way) {
        if (picture == null) return;
        // a dot is as large as the screen needs it, whole pixels
        int dot = Mth.ceil(Math.max(g.guiWidth() / 128f, g.guiHeight() / 72f));
        int w = WIDE * dot, h = TALL * dot;
        int x = (g.guiWidth() - w) / 2 - Math.round(yaw * dot * 0.5f),
                y = (g.guiHeight() - h) / 2 - Math.round(pitch * dot * 0.6f);
        y -= Math.round((1 - way) * h * 0.5f);
        RenderSystem.enableBlend();
        g.blit(ID, x, y, w, h, 0, 0, WIDE, TALL, WIDE, TALL);
        int dark = 0xFF05060A;
        if (x > 0) g.fill(0, 0, x, g.guiHeight(), dark);
        if (x + w < g.guiWidth()) g.fill(x + w, 0, g.guiWidth(), g.guiHeight(), dark);
        if (y > 0) g.fill(0, 0, g.guiWidth(), y, dark);
        if (y + h < g.guiHeight()) g.fill(0, y + h, g.guiWidth(), g.guiHeight(), dark);
    }

    void close() {
        if (picture != null) Minecraft.getInstance().getTextureManager().release(ID);
        picture = null;
    }
}
