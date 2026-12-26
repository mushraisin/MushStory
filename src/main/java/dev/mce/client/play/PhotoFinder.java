package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.ui.Ui;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * One looks down into a bag of leather folds at the picture on the glass (D173). Under it lie the strip with the pictures
 * taken and the scale of the lens. A resource pack can bring other pictures: {@code textures/gui/photo}.
 */
final class PhotoFinder {
    /** So much of the height of the window is the glass. */
    static final float SHARE = 0.72f;

    static final float NEAR = 1, FAR = 6;
    private static final int SIDE = 170, STEP = 60, ALL = SIDE * 2 + STEP;
    private static final int PLATE = 118, FILM = 34, MOST = 5;

    private final PhotoStore photos;
    /** How sure it is that something that matters is in the picture. */
    private float sure;

    PhotoFinder(PhotoStore photos) {
        this.photos = photos;
    }

    static ResourceLocation picture(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/photo/" + name + ".png");
    }

    void tick(boolean aimed) {
        sure += ((aimed ? 1 : 0) - sure) * 0.35f;
    }

    /**
     * @param up 0 to 1, how far it is raised
     * @param since ticks since the last picture was taken
     */
    void draw(GuiGraphics g, float up, float near, float since, List<String> wanted, Set<String> taken) {
        int w = g.guiWidth(), h = g.guiHeight();
        int tall = (int) (h * SHARE), wide = Math.min(w - 40, tall * PhotoStore.WIDE / PhotoStore.TALL);
        int x0 = (w - wide) / 2, y0 = (h - tall) / 2, x1 = x0 + wide, y1 = y0 + tall;
        shutter(g, x0, y0, x1, y1, since);
        g.pose().pushPose();
        float k = 1 + (1 - up) * 0.9f; // it comes from below up to the face
        g.pose().translate(w / 2f, h / 2f + (1 - up) * h * 0.35f, 0);
        g.pose().scale(k, k, 1);
        g.pose().translate(-w / 2f, -h / 2f, 0);
        g.setColor(1, 1, 1, Math.min(1, up * 1.4f));
        RenderSystem.enableBlend();
        folds(g, w, h, x0, y0, x1, y1);
        int shown = Math.min(MOST, wanted.size()), low = Math.min(y1 + 9, h - FILM - 1);
        for (int i = 0; i < shown; i++) g.blit(picture("film"), x0 + 8 + i * FILM, low, 0, 0, FILM, 34, FILM, 34);
        g.blit(picture("plate"), x1 - PLATE - 8, low + 6, 0, 0, PLATE, 22, PLATE, 22);
        // a strip longer than this has moved on to the last ones
        int from = Math.max(0, Math.min(taken.size() - MOST + 1, wanted.size() - MOST)), i = 0;
        for (String id : taken) {
            ResourceLocation photo = photos.of(id);
            if (photo != null && i >= from && i - from < shown)
                g.blit(photo, x0 + 11 + (i - from) * FILM, low + 8, 28, 18, 0, 0, 1, 1, 1, 1);
            i++;
        }
        g.setColor(1, 1, 1, 1);
        if (up > 0.96f) scale(g, x1 - PLATE - 8, low + 6, near);
        if (sure > 0.03f) { // the screws of the glass begin to shine, and so does the next piece of the strip
            for (int c = 0; c < 4; c++)
                FarLook.glow(g, c % 2 == 0 ? x0 - 6 : x1 + 6, c < 2 ? y0 - 6 : y1 + 6, 22, 0xFFFFC46A, sure * up * 0.9f);
            int next = taken.size() - from;
            if (next < shown) FarLook.glow(g, x0 + 8 + next * FILM + FILM / 2, low + 17, 26, 0xFFFFC46A, sure * up * 0.7f);
        }
        g.pose().popPose();
    }

    /** It is dark for a moment; then the flash goes out. */
    private static void shutter(GuiGraphics g, int x0, int y0, int x1, int y1, float since) {
        if (since < 2) g.fill(x0, y0, x1, y1, 0xFF050408);
        else if (since < 14) g.fill(x0, y0, x1, y1, Ui.fade(0xFFFFF4DC, 0.8f * (float) Math.exp((2 - since) / 3)));
    }

    /** The corners once, what is between them again and again. */
    private static void folds(GuiGraphics g, int w, int h, int x0, int y0, int x1, int y1) {
        ResourceLocation hood = picture("hood");
        int far = SIDE + STEP;
        for (int x = x0; x < x1; x += STEP) {
            int k = Math.min(STEP, x1 - x);
            g.blit(hood, x, y0 - SIDE, SIDE, 0, k, SIDE, ALL, ALL);
            g.blit(hood, x, y1, SIDE, far, k, SIDE, ALL, ALL);
        }
        for (int y = y0; y < y1; y += STEP) {
            int k = Math.min(STEP, y1 - y);
            g.blit(hood, x0 - SIDE, y, 0, SIDE, SIDE, k, ALL, ALL);
            g.blit(hood, x1, y, far, SIDE, SIDE, k, ALL, ALL);
        }
        for (int c = 0; c < 4; c++) {
            boolean left = c % 2 == 0, top = c < 2;
            g.blit(hood, left ? x0 - SIDE : x1, top ? y0 - SIDE : y1, left ? 0 : far, top ? 0 : far, SIDE, SIDE, ALL, ALL);
        }
        int dark = 0xFF08060B; // a very wide window
        if (x0 > SIDE) {
            g.fill(0, 0, x0 - SIDE, h, dark);
            g.fill(x1 + SIDE, 0, w, h, dark);
        }
        if (y0 > SIDE) {
            g.fill(0, 0, w, y0 - SIDE, dark);
            g.fill(0, y1 + SIDE, w, h, dark);
        }
    }

    /** How near the lens brings things: its numbers run under a mark that stands. */
    private static void scale(GuiGraphics g, int x, int y, float near) {
        var font = Minecraft.getInstance().font;
        int left = x + 10, right = x + 108, middle = x + PLATE / 2;
        g.enableScissor(left, y + 5, right, y + 17);
        for (int i = 0; i <= (FAR - NEAR) * 4; i++) {
            float z = NEAR + i / 4f;
            int at = middle + Math.round((float) Math.log(z / near) * 78);
            if (at < left - 6 || at > right + 6) continue;
            float edge = Mth.clamp(1.25f - Math.abs(at - middle) / 44f, 0.15f, 1);
            if (i % 4 == 0) {
                String n = String.valueOf((int) z);
                g.drawString(font, n, at - font.width(n) / 2, y + 7, Ui.text(0xFFF2DDB0, edge), false);
            } else g.fill(at, y + 10, at + 1, y + 13, Ui.fade(0xFFB4935E, edge));
        }
        g.disableScissor();
        for (int i = 0; i < 3; i++) g.fill(middle - 2 + i, y + 3 + i, middle + 3 - i, y + 4 + i, 0xFFE2553C);
    }
}
