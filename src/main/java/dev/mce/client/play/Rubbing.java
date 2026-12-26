package dev.mce.client.play;

import java.util.List;
import java.util.Random;

/**
 * Paper on a side of a thing and charcoal over it (D157). What is raised gets dark, what is cut in stays light, so the
 * words come out while the player rubs. Counts only with dots; {@link RubbingSheet} shows it.
 */
final class Rubbing {
    /** Words in dots of the font, broken into rows for a width. */
    interface Writer {
        /** Each row is [y][x]. */
        List<boolean[][]> rows(int room);
    }

    /** From a row of words to the next one. */
    static final int ROW = 11;

    private static final int EDGE = 3;
    private static final int[] COAL = {38, 34, 42}, PAPER = {226, 212, 184};
    private static final double ANGLE = Math.toRadians(38);
    private static final float TONES = 7;

    final int width, height;
    /** How much charcoal stays at a place, and how much there is. */
    private final float[] takes, ink;

    private final float[] grain;
    private final int[] paper;
    private final boolean[] letter, thing;
    private int counted;

    /** @param side the side of the thing as ARGB, {@code size} dots wide and high */
    Rubbing(int width, int height, int size, int[] side, Writer words, long seed) {
        this.width = width;
        this.height = height;
        int n = width * height;
        takes = new float[n];
        ink = new float[n];
        grain = new float[n];
        paper = new int[n];
        letter = new boolean[n];
        thing = new boolean[n];
        Random random = new Random(seed);
        sheet(random);
        lay(size, side, words);
        for (boolean l : letter) if (l) counted++;
        if (counted == 0) for (boolean t : thing) if (t) counted++;
    }

    /** So large may the picture of the side be on such a sheet, whole dots for each of the 16 of an item. */
    static int size(int width, int height) {
        return Math.max(16, Math.min(width - 44, height - 92) / 16 * 16);
    }

    // --- the sheet ---

    private void sheet(Random random) {
        float[] fine = noise(random, 1), wide = noise(random, 14), scratch = noise(random, 0);
        int[] left = torn(random, height), right = torn(random, height), top = torn(random, width);
        int[] bottom = torn(random, width);
        for (int y = 0, i = 0; y < height; y++) {
            for (int x = 0; x < width; x++, i++) {
                double along = x * Math.sin(ANGLE) + y * Math.cos(ANGLE);
                grain[i] = (float) Math.clamp(0.88 + 0.12 * scratch[i] + 0.12 * Math.sin(along * 2.1 + fine[i]), 0.4, 1.12);
                boolean on = x >= left[y] && x < width - right[y] && y >= top[x] && y < height - bottom[x];
                if (!on) continue;
                boolean dark = x + 1 >= width - right[y] || y + 1 >= height - bottom[x];
                boolean bright = x - 1 < left[y] || y - 1 < top[x];
                float tone = 1 + 0.02f * Math.round(fine[i]) + 0.018f * wide[i];
                if (x == width / 2 || y == height / 2) tone *= 0.94f; // it was folded
                if (x == width / 2 + 1) tone *= 1.04f;
                if (dark) tone *= 0.72f;
                else if (bright) tone *= 1.12f;
                paper[i] = 0xFF000000 | mix(tone, 0, 0) << 16 | mix(tone, 0, 1) << 8 | mix(tone, 0, 2);
            }
        }
    }

    private static int[] torn(Random random, int n) {
        int[] out = new int[n];
        int near = 0, far = 0;
        for (int i = 0; i < n; i++) {
            if (i % 4 == 0) near = random.nextInt(3);
            if (i % 11 == 0) far = random.nextInt(2);
            out[i] = EDGE - 2 + near + far;
        }
        return out;
    }

    /** Smooth over so many dots, mostly between -2 and 2. */
    private float[] noise(Random random, int soft) {
        float[] a = new float[width * height];
        for (int i = 0; i < a.length; i++) a[i] = (float) random.nextGaussian();
        for (int pass = 0; pass < 2 && soft > 0; pass++) {
            a = smooth(a, soft, 1, width, height);
            a = smooth(a, soft, width, height, width);
        }
        double sum = 0;
        for (float v : a) sum += v * v;
        float by = (float) Math.sqrt(a.length / Math.max(1e-9, sum));
        for (int i = 0; i < a.length; i++) a[i] *= by;
        return a;
    }

    private static float[] smooth(float[] a, int soft, int step, int n, int lines) {
        float[] out = new float[a.length];
        int line = step == 1 ? n : 1;
        for (int l = 0; l < lines; l++) {
            float sum = 0;
            for (int k = -soft; k <= soft; k++) sum += a[l * line + Math.clamp(k, 0, n - 1) * step];
            for (int i = 0; i < n; i++) {
                out[l * line + i * step] = sum / (2 * soft + 1);
                sum += a[l * line + Math.min(n - 1, i + soft + 1) * step] - a[l * line + Math.max(0, i - soft) * step];
            }
        }
        return out;
    }

    // --- what is under it ---

    private void lay(int size, int[] side, Writer words) {
        int x0 = (width - size) / 2, first = size, end = 0;
        for (int i = 0; i < side.length; i++)
            if (side[i] >>> 24 > 100) {
                first = Math.min(first, i / size);
                end = Math.max(end, i / size + 1);
            }
        int high = Math.max(0, end - first); // a flat thing seen from its edge is only a line
        // on the thing itself, if there is room; else below it
        for (int scale = 3; scale > 0; scale--) {
            int y0 = Math.round((height - high) * (high > size / 2 ? 0.42f : 0.5f)) - Math.min(first, size - high);
            List<boolean[][]> rows = words.rows(size * 3 / 4 / scale);
            if (rows.isEmpty()) {
                thing(size, side, x0, y0);
                return;
            }
            if (rows.size() * scale > (scale == 1 ? 5 : 4) || !fits(rows, scale, size, side)) continue;
            thing(size, side, x0, y0);
            write(rows, scale, y0 + size / 2 - rows.size() * ROW * scale / 2);
            return;
        }
        int scale = 2;
        List<boolean[][]> rows = words.rows((width - 52) / scale);
        int most = Math.max(1, (height - high - 2 * EDGE - 26) / ROW);
        if (rows.size() * scale > Math.min(4, most)) rows = words.rows((width - 52) / (scale = 1));
        if (rows.size() * scale > most) rows = rows.subList(0, most);
        int step = ROW * scale, top = (height - high - 9 - rows.size() * step) / 2, low = top + high + 9;
        thing(size, side, x0, top - Math.min(first, size - high));
        int wide = 0;
        for (boolean[][] r : rows) wide = Math.max(wide, r[0].length * scale);
        for (int y = low - 4; y < Math.min(height, low + rows.size() * step + 3); y++)
            for (int x = (width - wide) / 2 - 8; x < (width + wide) / 2 + 8; x++) takes[y * width + x] = 0.84f;
        write(rows, scale, low);
    }

    private static boolean solid(int size, int[] side, int x, int y) {
        return x >= 0 && y >= 0 && x < size && y < size && (side[y * size + x] >>> 24) > 100;
    }

    private static boolean fits(List<boolean[][]> rows, int scale, int size, int[] side) {
        int top = size / 2 - rows.size() * ROW * scale / 2;
        for (int r = 0; r < rows.size(); r++) {
            int half = rows.get(r)[0].length * scale / 2 + 7;
            for (int y = top + r * ROW * scale - 6; y < top + (r + 1) * ROW * scale + 5; y += 2)
                for (int x = size / 2 - half; x <= size / 2 + half; x += 2) if (!solid(size, side, x, y)) return false;
        }
        return true;
    }

    private static float light(int c) {
        return ((c >> 16 & 255) * 0.3f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f) / 255;
    }

    private void thing(int size, int[] side, int x0, int y0) {
        for (int i = 0; i < takes.length; i++) takes[i] = 0.11f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!solid(size, side, x, y)) continue;
                int at = (y0 + y) * width + x0 + x;
                thing[at] = true;
                float own = light(side[y * size + x]), much = 0.8f + (0.5f - own) * 0.24f;
                boolean edge = false;
                for (int k = 1; k <= 3 && !edge; k++)
                    edge = !solid(size, side, x - k, y)
                            || !solid(size, side, x + k, y)
                            || !solid(size, side, x, y - k)
                            || !solid(size, side, x, y + k);
                if (edge) much = 0.96f;
                else {
                    // a step from a dark dot to a light one has a bright line and a dark one
                    float step = own - light(side[y * size + x - 1]) + own - light(side[(y - 1) * size + x]);
                    if (step > 0.1f) much -= 0.3f;
                    else if (step < -0.1f) much += 0.22f;
                }
                takes[at] = much;
            }
        }
    }

    private void write(List<boolean[][]> rows, int scale, int top) {
        for (int r = 0; r < rows.size(); r++) {
            boolean[][] row = rows.get(r);
            int high = row.length * scale, wide = row[0].length * scale, x0 = (width - wide) / 2;
            int y0 = top + r * ROW * scale;
            // around the words the thing is smooth
            for (int y = y0 - 3; y < y0 + high + 2; y++)
                for (int x = x0 - 4; x < x0 + wide + 4; x++) set(x, y, scale == 1 ? 1.02f : 0.92f, false);
            for (int pass = 0; pass < 2; pass++)
                for (int y = 0; y < high; y++)
                    for (int x = 0; x < wide; x++)
                        if (row[y / scale][x / scale]) set(x0 + x + 1 - pass, y0 + y + 1 - pass, pass == 0 ? 1.05f : 0.02f, pass == 1);
        }
    }

    private void set(int x, int y, float much, boolean word) {
        if (x < 0 || y < 0 || x >= width || y >= height) return;
        takes[y * width + x] = much;
        letter[y * width + x] = word;
    }

    // --- charcoal ---

    /** Charcoal goes from one point to another. */
    void rub(double x0, double y0, double x1, double y1) {
        double dx = x1 - x0, dy = y1 - y0, long2 = Math.max(1e-6, dx * dx + dy * dy);
        int far = 9;
        for (int y = (int) Math.max(0, Math.min(y0, y1) - far); y < Math.min(height, Math.max(y0, y1) + far); y++) {
            for (int x = (int) Math.max(0, Math.min(x0, x1) - far); x < Math.min(width, Math.max(x0, x1) + far); x++) {
                double k = Math.clamp(((x - x0) * dx + (y - y0) * dy) / long2, 0, 1);
                double away = Math.hypot(x - x0 - dx * k, y - y0 - dy * k);
                int i = y * width + x;
                double much = Math.clamp((8 + 1.6 * (grain[i] - 0.88) / 0.12 - away) / 2.5, 0, 1);
                if (much > 0) ink[i] += (float) ((1 - ink[i]) * much * 0.6);
            }
        }
    }

    /** The rest comes out by itself, from one corner to the other; {@code done} goes from 0 to 1. */
    void finish(double done) {
        double all = width * Math.cos(ANGLE) + height * Math.sin(ANGLE), front = done * (all + 60);
        for (int y = 0, i = 0; y < height; y++) {
            for (int x = 0; x < width; x++, i++) {
                if (takes[i] <= 0.11f && !letter[i]) continue;
                float much = (float) Math.clamp((front - x * Math.cos(ANGLE) - y * Math.sin(ANGLE)) / 60, 0, 0.94);
                if (much > ink[i]) ink[i] = much;
            }
        }
    }

    /** How much of the words is seen, or of the thing when there are none. */
    float shown() {
        if (counted == 0) return 1;
        boolean words = false;
        int n = 0;
        for (int i = 0; i < ink.length; i++) {
            words |= letter[i];
            if (letter[i] && ink[i] > 0.5f) n++;
        }
        if (words) return n / (float) counted;
        for (int i = 0; i < ink.length; i++) if (thing[i] && ink[i] > 0.5f) n++;
        return n / (float) counted;
    }

    private static int mix(float tone, float coal, int channel) {
        return Math.clamp(Math.round(PAPER[channel] * tone * (1 - coal) + COAL[channel] * coal), 0, 255);
    }

    /** ARGB; nothing beside the paper. */
    int color(int x, int y) {
        int i = y * width + x, p = paper[i];
        if (p == 0) return 0;
        float much = Math.round(Math.min(1, takes[i] * ink[i] * grain[i]) * TONES) / TONES * 0.93f;
        int out = 0xFF000000;
        for (int c = 0; c < 3; c++) {
            int shift = 16 - 8 * c, own = p >> shift & 255;
            out |= Math.round(own * (1 - much) + COAL[c] * much) << shift;
        }
        return out;
    }
}
