package dev.mce.client.play;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;

/** Words of the font of the game dot by dot, to be cut into things (D157, D158). Only while a window is drawn. */
final class Letters {
    private static final int HIGH = 12, CELL = 14;

    private Letters() {}

    /** A row of words, [y][x], ten dots high. */
    static boolean[][] row(FormattedCharSequence words) {
        Font font = Minecraft.getInstance().font;
        int w = Math.max(1, font.width(words)), h = 10;
        int[] all = ThingPicture.shot(w, h, g -> g.drawString(font, words, 0, 1, 0xFFFFFFFF, false));
        boolean[][] dots = new boolean[h][w];
        for (int i = 0; i < all.length; i++) dots[i / w][i % w] = all[i] >>> 24 > 100;
        return dots;
    }

    /** Each sign for itself, without the empty dots around it. */
    static List<boolean[][]> signs(String signs) {
        Font font = Minecraft.getInstance().font;
        int n = signs.length(), w = n * CELL;
        int[] all = ThingPicture.shot(w, HIGH, g -> {
            for (int i = 0; i < n; i++) g.drawString(font, signs.substring(i, i + 1), i * CELL, 2, 0xFFFFFFFF, false);
        });
        List<boolean[][]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int x0 = CELL, x1 = 0, y0 = HIGH, y1 = 0;
            for (int y = 0; y < HIGH; y++)
                for (int x = 0; x < CELL; x++)
                    if (all[y * w + i * CELL + x] >>> 24 > 100) {
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x + 1);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y + 1);
                    }
            boolean[][] sign = new boolean[Math.max(1, y1 - y0)][Math.max(1, x1 - x0)];
            for (int y = y0; y < y1; y++)
                for (int x = x0; x < x1; x++) sign[y - y0][x - x0] = all[y * w + i * CELL + x] >>> 24 > 100;
            out.add(sign);
        }
        return out;
    }
}
