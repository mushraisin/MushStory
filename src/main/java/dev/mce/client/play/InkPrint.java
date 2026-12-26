package dev.mce.client.play;

import java.util.Arrays;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** What a rubber stamp leaves on paper (D159): large letters in a frame, a little askew, with worn places. */
final class InkPrint {
    private static final int BIG = 2, EDGE = 6;

    private final Painted picture;

    /** @param words short; only while a window is drawn */
    InkPrint(String words, int color, long seed) {
        boolean[][] row = tight(Letters.row(Component.literal(words).getVisualOrderText()));
        int w = row[0].length * BIG + 2 * EDGE, lean = w / 14, h = row.length * BIG + 2 * EDGE;
        int wide = w + 2, high = h + lean + 2;
        int[] dots = new int[wide * high];
        Random random = new Random(seed);
        float[] patch = new float[(wide / 6 + 2) * (high / 5 + 2)];
        for (int i = 0; i < patch.length; i++) patch[i] = random.nextFloat();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int side = Math.min(Math.min(x, w - 1 - x), Math.min(y, h - 1 - y));
                int lx = (x - EDGE) / BIG, ly = (y - EDGE) / BIG;
                boolean letter = x >= EDGE && y >= EDGE && ly < row.length && lx < row[0].length && row[ly][lx];
                if (!letter && !(side < 2 && side + Math.min(x, w - 1 - x) > 0) && side != 3) continue;
                float ink = patch[(y / 5) * (wide / 6 + 2) + x / 6] * 0.6f + random.nextFloat() * 0.55f;
                if (ink < 0.24f) continue; // the rubber did not touch here
                int alpha = (int) (255 * Math.min(0.92f, 0.45f + ink * 0.55f));
                dots[(y + lean - x * lean / w) * wide + x] = alpha << 24 | color & 0xFFFFFF; // up by whole dots
            }
        picture = new Painted(wide, high);
        picture.paint(dots);
    }

    /** Without the empty rows above and below. */
    private static boolean[][] tight(boolean[][] all) {
        int from = 0, to = all.length;
        while (from < to - 1 && empty(all[from])) from++;
        while (to > from + 1 && empty(all[to - 1])) to--;
        return Arrays.copyOfRange(all, from, to);
    }

    private static boolean empty(boolean[] row) {
        for (boolean b : row) if (b) return false;
        return true;
    }

    int width() {
        return picture.width;
    }

    void draw(GuiGraphics g, int x, int y) {
        picture.draw(g, x, y);
    }

    void close() {
        picture.close();
    }
}
