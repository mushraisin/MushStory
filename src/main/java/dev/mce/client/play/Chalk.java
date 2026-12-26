package dev.mce.client.play;

/** Digits written by hand with chalk (D158). */
final class Chalk {
    static final int WIDE = 26, HIGH = 36;

    /** Lines of each digit on a field of 10 x 16; a new line begins after a gap. */
    private static final double[][][] LINES = {
        {{5, 1, 2, 3, 1, 8, 2, 13, 5, 15, 8, 13, 9, 8, 8, 3, 5, 1}},
        {{2, 4, 5.4, 1, 5, 8, 5.2, 15}},
        {{1.4, 4, 3, 1.4, 6, 1, 8.4, 3.4, 8, 6.6, 4, 11, 1, 15, 5, 14.2, 9, 15}},
        {{1.6, 2.4, 5, 1, 8.2, 3, 7.4, 6, 4.2, 7.4, 8, 9, 8.8, 12, 6, 15, 1.4, 13.6}},
        {{6.6, 1, 3.6, 6, 1, 10.4, 5, 10, 9.2, 10.2}, {7, 6, 6.6, 15}},
        {{8.4, 1.2, 2.6, 1.2, 2, 7, 5.4, 6.2, 8.6, 8.6, 8.4, 12.4, 5.4, 15, 1.4, 13.8}},
        {{7.6, 1, 4, 4, 1.6, 9, 2, 13, 5, 15, 8.4, 12.8, 8, 9.6, 5, 8.2, 2, 10}},
        {{1.2, 1.6, 5, 1.2, 9, 1.4, 6.4, 7, 4.2, 15}, {3, 8, 7.6, 7.6}},
        {{5, 7.4, 2, 4.8, 2.6, 2, 5.4, 1, 8, 2.6, 7.4, 5.4, 5, 7.4, 1.8, 10, 1.6, 13, 5, 15, 8.4, 13, 8, 10, 5, 7.4}},
        {{8.2, 5, 5.4, 7.6, 2.2, 6, 2, 3, 5, 1, 8, 2.6, 8.4, 6, 7, 11, 5, 15}}
    };

    private Chalk() {}

    /** Paints a digit into dots; light 0..1. */
    static void digit(int[] dots, int wide, int x0, int y0, int digit, float light, int color) {
        for (int y = 0; y < HIGH; y++)
            for (int x = 0; x < WIDE; x++) {
                double near = 9;
                for (double[] line : LINES[digit])
                    for (int i = 0; i + 3 < line.length; i += 2) near = Math.min(near, far(x, y, line, i));
                int grain = grain(x0 + x, y0 + y + digit * 31);
                // the chalk is thick in the middle of the stroke, on the edges it only catches the rough places
                double much = near < 1.1 ? 0.95 : near < 2.2 ? 0.72 : near < 3 ? 0.22 : 0;
                if (much == 0 || grain % 100 > much * 100) continue;
                double tone = light * (0.72 + grain / 100 % 28 * 0.01);
                dots[(y0 + y) * wide + x0 + x] = (int) (tone * 255) << 24 | color & 0xFFFFFF;
            }
    }

    private static double far(double x, double y, double[] line, int i) {
        double ax = line[i] * 2.2 + 2, ay = line[i + 1] * 2 + 2, bx = line[i + 2] * 2.2 + 2, by = line[i + 3] * 2 + 2;
        double dx = bx - ax, dy = by - ay, t = Math.clamp(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0, 1);
        return Math.hypot(x - ax - t * dx, y - ay - t * dy);
    }

    private static int grain(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return (h ^ h >>> 16) >>> 1;
    }
}
