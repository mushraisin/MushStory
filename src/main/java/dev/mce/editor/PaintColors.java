package dev.mce.editor;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** The colours of the painter: the one that is painted with, any other one, and those the picture has already. */
final class PaintColors {
    private static final int SWATCH = 12, MOST = 80;

    final ColorBox box = new ColorBox();
    /** aarrggbb. */
    int now = 0xFFFFFFFF;

    private final NativeImage image;
    private final Runnable before, after;
    private final int side, top;
    private int[] own = {};

    /** @param before, after a change of the picture */
    PaintColors(NativeImage image, int side, int top, Runnable before, Runnable after) {
        this.image = image;
        this.side = side;
        this.top = top;
        this.before = before;
        this.after = after;
        look();
        if (own.length > 0) now = own[0];
    }

    /** Colours are aarrggbb here and aabbggrr in the picture. */
    static int swap(int c) {
        return c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255;
    }

    /** What the picture is made of, the most used first. */
    void look() {
        Map<Integer, Integer> all = new HashMap<>();
        for (int c : image.getPixelsRGBA()) if (c >>> 24 != 0) all.merge(swap(c), 1, Integer::sum);
        own = all.entrySet().stream()
                .sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed())
                .limit(MOST)
                .mapToInt(Map.Entry::getKey)
                .toArray();
    }

    /** A colour that was painted with is in the palette from then on. */
    void keep() {
        if (Arrays.stream(own).anyMatch(c -> c == now)) return;
        own = IntStream.concat(IntStream.of(now), Arrays.stream(own)).toArray();
    }

    private int shown(int foot) {
        return Math.min(own.length, Math.max(0, (foot - top - 22) / (SWATCH + 1)) * 6);
    }

    /** Which one is under the mouse, -1: none. */
    int at(double mx, double my, int foot) {
        int cx = (int) Math.floor((mx - 11) / (SWATCH + 1)), cy = (int) Math.floor((my - top - 18) / (SWATCH + 1));
        int i = cy * 6 + cx;
        return cx >= 0 && cx < 6 && cy >= 0 && i < shown(foot) ? i : -1;
    }

    private boolean strip(double mx, double my) {
        return mx >= 11 && mx < side - 5 && my >= top && my < top + 14;
    }

    void render(GuiGraphics g, Font font, int mx, int my, int foot) {
        g.fill(11, top, side - 5, top + 14, strip(mx, my) || box.open() ? Ui.gold() : 0xFF10131A);
        g.fill(12, top + 1, side - 6, top + 13, now | 0xFF000000);
        String other = Ui.fit(font, I18n.get("mce.editor.paint.other"), side - 22);
        boolean pale = (now >> 16 & 255) * 3 + (now >> 8 & 255) * 6 + (now & 255) > 1280;
        g.drawString(font, other, (side + 6 - font.width(other)) / 2, top + 3, pale ? 0xFF14161C : 0xFFFFFFFF, false);
        for (int i = 0; i < shown(foot); i++) {
            int x = 11 + i % 6 * (SWATCH + 1), y = top + 18 + i / 6 * (SWATCH + 1);
            g.fill(x, y, x + SWATCH, y + SWATCH, own[i]);
            if (own[i] == now) Ui.frame(g, x - 1, y - 1, x + SWATCH + 1, y + SWATCH + 1, Ui.gold());
        }
    }

    boolean click(double mx, double my, int button, int foot) {
        if (strip(mx, my)) {
            open(now, foot, () -> {}, c -> now = 0xFF000000 | c);
            return true;
        }
        int i = at(mx, my, foot);
        if (i < 0) return false;
        now = own[i];
        if (button == 1) exchange(i, foot);
        return true;
    }

    /** Another colour in the place of this one, everywhere in the picture and at once. */
    private void exchange(int i, int foot) {
        int was = own[i];
        int[] dots = image.getPixelsRGBA();
        open(was, foot, before, c -> {
            int to = was & 0xFF000000 | c;
            for (int k = 0; k < dots.length; k++)
                if (swap(dots[k]) == was) image.setPixelRGBA(k % image.getWidth(), k / image.getWidth(), swap(to));
            after.run();
            if (i < own.length) own[i] = to;
            now = to;
        });
    }

    private void open(int from, int foot, Runnable begin, IntConsumer to) {
        box.open(side + 8, Math.min(top, foot - ColorBox.HEIGHT - 4), from & 0xFFFFFF, begin, to);
    }
}
