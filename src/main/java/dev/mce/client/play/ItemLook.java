package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * A thing as large as its cells (D102). A long one, which the game paints from corner to corner, is stood up dot by dot:
 * each dot goes to two beside each other, so nothing is blurred. Works for things of any mod.
 */
final class ItemLook {
    /** @param scale of one dot on the screen, wide and high in dots */
    private record Upright(ResourceLocation texture, float scale, int wide, int high) {}

    private static final int CELL = BagBoard.CELL;

    private final Map<ResourceLocation, Upright> stood = new HashMap<>();

    /** @param dim how much it is there, 0 to 1 */
    void draw(GuiGraphics g, LocalPlayer p, ItemStack s, int x, int y, int w, int h, boolean turned, float dim) {
        int wide = w * CELL, high = h * CELL;
        g.pose().pushPose();
        g.pose().translate(x + wide / 2f, y + high / 2f, 0);
        if (turned) {
            g.pose().mulPose(Axis.ZP.rotationDegrees(90));
            int k = wide;
            wide = high;
            high = k;
        }
        Upright up = wide <= CELL && high > CELL ? upright(p, s) : null;
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, dim);
        if (up != null) {
            g.pose().scale(up.scale, up.scale, 1);
            g.pose().translate(-(up.wide / 2), -(up.high / 2), 100);
            g.blit(up.texture, 0, 0, 0, 0, up.wide, up.high, up.wide, up.high);
        } else {
            int k = Math.max(1, Math.min(wide - 4, high - 4) / 16);
            g.pose().scale(k, k, 1);
            g.renderItem(p, s, -8, -8, 0);
        }
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    /** How many there are and how worn it is, in the lower right corner. */
    static void count(GuiGraphics g, ItemStack s, int x, int y, int w, int h) {
        g.renderItemDecorations(Minecraft.getInstance().font, s, x + w * CELL - 18, y + h * CELL - 18);
    }

    private Upright upright(LocalPlayer p, ItemStack s) {
        var model = Minecraft.getInstance().getItemRenderer().getModel(s, p.level(), p, 0);
        if (model.isGui3d() || model.isCustomRenderer()) return null;
        TextureAtlasSprite only = null;
        for (BakedQuad q : model.getQuads(null, null, RandomSource.create(42))) {
            boolean colored = q.isTinted()
                    && (Minecraft.getInstance().getItemColors().getColor(s, q.getTintIndex()) | 0xFF000000) != -1;
            if (colored || only != null && q.getSprite() != only) return null; // of several pictures
            only = q.getSprite();
        }
        if (only == null) return null;
        TextureAtlasSprite of = only;
        return stood.computeIfAbsent(of.contents().name(), n -> stand(n, of));
    }

    private static Upright stand(ResourceLocation name, TextureAtlasSprite of) {
        int n = of.contents().width();
        if (of.contents().height() != n || n > 256) return null;
        NativeImage from = of.contents().getOriginalImage();
        int left = 2 * n, right = -1, top = 2 * n, low = -1;
        for (int x = 0; x < n; x++)
            for (int y = 0; y < n; y++) {
                if (from.getPixelRGBA(x, y) >>> 24 == 0) continue;
                int u = x + y, v = y - x + n - 1;
                left = Math.min(left, u);
                right = Math.max(right, u + 1);
                top = Math.min(top, v);
                low = Math.max(low, v);
            }
        float scale = 16f / n;
        int wide = right - left + 1, high = low - top + 1;
        if (right < 0 || wide * scale > CELL || high < wide * 1.4f) return null; // does not lie from corner to corner
        NativeImage out = new NativeImage(wide, high, true);
        for (int x = 0; x < n; x++)
            for (int y = 0; y < n; y++) {
                int c = from.getPixelRGBA(x, y);
                if (c >>> 24 == 0) continue;
                for (int k = 0; k < 2; k++) out.setPixelRGBA(x + y + k - left, y - x + n - 1 - top, c);
            }
        var id = Minecraft.getInstance()
                .getTextureManager()
                .register(
                        "mce_upright/" + name.toDebugFileName().toLowerCase(java.util.Locale.ROOT),
                        new DynamicTexture(out));
        return new Upright(id, scale, wide, high);
    }

    void clear() {
        stood.values().forEach(u -> {
            if (u != null) Minecraft.getInstance().getTextureManager().release(u.texture);
        });
        stood.clear();
    }
}
