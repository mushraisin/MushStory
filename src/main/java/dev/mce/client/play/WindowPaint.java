package dev.mce.client.play;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.MceServices;
import dev.mce.client.ui.Paints;
import dev.mce.core.Look;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * Pictures of windows in the colours of the style (D103). Nearly all windows, also those of other mods, are painted in
 * the greys of the game; each grey gets the colour that stands at its place in {@code gui/window/<style>_tones.png}, and
 * the plain panel gets {@code gui/window/<style>.png}. What is not grey stays: gauges, flames, liquids.
 */
final class WindowPaint implements Paints {
    /** The grey of a panel in the game. */
    private static final int PANEL = 0xC6, SLOT = 0x8B, SLOT_EDGE = 0xDA;
    /** So far apart red, green and blue may be in a grey. */
    private static final int GREY = 10;

    private final Map<ResourceLocation, ResourceLocation> painted = new HashMap<>();
    private String style;
    private NativeImage tones, panel, rim;

    /** @return whether there are colours for the style that is worn */
    boolean ready() {
        String now = MceServices.look().style().id();
        if (!now.equals(style)) {
            clear();
            style = now;
            tones = read(now + "_tones");
            panel = read(now);
            rim = read(now + "_rim");
        }
        return tones != null && panel != null;
    }

    private static NativeImage read(String name) {
        var at = Minecraft.getInstance()
                .getResourceManager()
                .getResource(ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/window/" + name + ".png"));
        if (at.isEmpty()) return null;
        try (var in = at.get().open()) {
            return NativeImage.read(in);
        } catch (IOException e) {
            return null;
        }
    }

    void clear() {
        painted.forEach((from, to) -> {
            if (!to.equals(from)) Minecraft.getInstance().getTextureManager().release(to);
        });
        painted.clear();
        if (tones != null) tones.close();
        if (panel != null) panel.close();
        if (rim != null) rim.close();
        tones = panel = rim = null;
        style = null;
    }

    @Override
    public ResourceLocation picture(ResourceLocation of) {
        ResourceLocation to = painted.get(of);
        if (to == null) painted.put(of, to = paint(of));
        return to;
    }

    @Override
    public int words(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        boolean grey = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= GREY;
        if (!grey || r >= 0x90) return color; // only the dark grey of a heading; white ones have a shadow
        return color & 0xFF000000 | MceServices.look().onPanel(Look.Tone.SOFT) & 0xFFFFFF;
    }

    private ResourceLocation paint(ResourceLocation of) {
        if (of.getNamespace().equals("mce")) return of;
        NativeImage im = load(of);
        if (im == null) return of;
        int wide = im.getWidth(), high = im.getHeight();
        int[] was = new int[wide]; // the row above, as it was
        for (int y = 0; y < high; y++) {
            int before = 0;
            for (int x = 0; x < wide; x++) {
                int c = im.getPixelRGBA(x, y), above = was[x], beside = before;
                was[x] = before = c;
                if (c >>> 24 == 0 || !grey(c)) continue;
                int g = c >> 8 & 255;
                if (g > 0xF0 && (slot(above) || slot(beside))) g = SLOT_EDGE;
                int to = g == PANEL
                        ? panel.getPixelRGBA(x % panel.getWidth(), y % panel.getHeight())
                        : tones.getPixelRGBA(g, 0);
                im.setPixelRGBA(x, y, c & 0xFF000000 | to & 0xFFFFFF);
            }
        }
        if (rim != null && wide >= 128 && of.getPath().startsWith("textures/")) rim(im);
        var id = ResourceLocation.fromNamespaceAndPath("mce", "painted/" + of.getNamespace() + "/" + of.getPath());
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(im));
        return id;
    }

    private static boolean grey(int c) {
        int r = c & 255, g = c >> 8 & 255, b = c >> 16 & 255;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= GREY;
    }

    private static boolean slot(int c) {
        return c >>> 24 != 0 && grey(c) && (c >> 8 & 255) == SLOT;
    }

    /** A seam along the edge of the window, when the picture has one in its upper left corner. */
    private void rim(NativeImage im) {
        int w = 0, h = 0;
        while (w < im.getWidth() && im.getPixelRGBA(w, 12) >>> 24 != 0) w++;
        while (h < im.getHeight() && im.getPixelRGBA(12, h) >>> 24 != 0) h++;
        if (w < 100 || h < 60) return;
        for (int row = 0; row < 2; row++) {
            int in = 4 + row;
            for (int x = in; x < w - in; x++) {
                dot(im, x, in, x - in, row);
                dot(im, x, h - 1 - in, x - in, row);
            }
            for (int y = in + 1; y < h - 1 - in; y++) {
                dot(im, in, y, y - in, row);
                dot(im, w - 1 - in, y, y - in, row);
            }
        }
    }

    /** Only on the plain panel: what the window has there of its own stays. */
    private void dot(NativeImage im, int x, int y, int along, int row) {
        int is = panel.getPixelRGBA(x % panel.getWidth(), y % panel.getHeight()) & 0xFFFFFF;
        int c = rim.getPixelRGBA(along % rim.getWidth(), row);
        if (c >>> 24 != 0 && (im.getPixelRGBA(x, y) & 0xFFFFFF) == is) im.setPixelRGBA(x, y, c);
    }

    private static NativeImage load(ResourceLocation of) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getTextureManager().getTexture(of) instanceof TextureAtlas atlas) { // all signs in one: read back
            atlas.bind();
            int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            NativeImage im = new NativeImage(w, h, false);
            im.downloadTexture(0, false);
            return im;
        }
        var at = mc.getResourceManager().getResource(of);
        if (at.isEmpty()) return null;
        try (var in = at.get().open()) {
            return NativeImage.read(in);
        } catch (IOException e) {
            return null;
        }
    }
}
