package dev.mce.client.play;

import java.util.List;
import net.minecraft.util.Mth;

/**
 * Where the pieces of coloured glass are (D109): every skill has a part of the picture, divided into as many pieces as it
 * holds memories. One number for each dot.
 */
final class Glass {
    static final List<String> LOOKS = List.of("wing", "window", "jug");
    static final int OUT = -1, FRAME = -2, EDGE = 1000, MIDDLE = 900;
    private static final int SPLIT = -8;
    /** The outline of the wing: how far the edge is at which angle. */
    private static final double[]
            ANGLE = {-88, -80, -70, -60, -53, -46, -36, -26, -16, SPLIT, 0, 12, 26, 38, 50, 62, 74, 84, 92},
            FAR = {10, 60, 118, 150, 154, 128, 122, 128, 122, 104, 122, 160, 194, 222, 232, 214, 164, 90, 10};
    /** The outline of the jug: how wide it is at which height, from above. */
    private static final double[] HEIGHT = {0, .035, .06, .16, .22, .46, .72, .9, .94, 1},
            WIDE = {50, 52, 40, 35, 44, 92, 78, 46, 52, 52};

    final String look;
    final int w, h, ox, oy;
    /** {@code skill * 3 + piece}, {@link #EDGE} + skill, or one of the others. */
    final int[] cell;
    /** The dark lines between them. */
    final boolean[] lead;
    /** From the middle to the edge, 0 to 1. */
    final float[] out;

    private final int[] holds;
    private final double size;
    private double[] seedX, seedY;

    /** @param holds how many pieces each skill has; @param size 1 is as large as it is drawn above */
    Glass(String look, int[] holds, double size) {
        this.look = LOOKS.contains(look) ? look : LOOKS.get(0);
        this.holds = holds;
        this.size = size;
        double[] box = switch (this.look) {
            case "window" -> new double[] {250, 250, 125, 125};
            case "jug" -> new double[] {200, 250, 100, 125};
            default -> new double[] {226, 330, 24, 196};
        };
        w = (int) Math.ceil(box[0] * size);
        h = (int) Math.ceil(box[1] * size);
        ox = (int) (box[2] * size);
        oy = (int) (box[3] * size);
        cell = new int[w * h];
        lead = new boolean[w * h];
        out = new float[w * h];
        if (this.look.equals("jug")) seeds();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) cell[y * w + x] = at(y * w + x, (x + 0.5 - ox) / size, (y + 0.5 - oy) / size);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = cell[y * w + x];
                lead[y * w + x] = c != here(x + 1, y) || c != here(x, y + 1) || c != here(x + 1, y + 1);
                if (c == OUT && here(x + 1, y) == FRAME) lead[y * w + x] = false;
            }
    }

    int here(int x, int y) {
        return x < 0 || y < 0 || x >= w || y >= h ? OUT : cell[y * w + x];
    }

    /** Which skill is there, also at the edge of its part; -1: none. */
    int skill(int x, int y) {
        int c = here(x, y);
        return c >= EDGE ? c - EDGE : c >= 0 && c < MIDDLE ? c / 3 : -1;
    }

    /** The middle of a pane, from the left upper corner. */
    double[] middle(int pane) {
        double sx = 0, sy = 0, n = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (cell[y * w + x] == pane) {
                    sx += x + 0.5;
                    sy += y + 0.5;
                    n++;
                }
        return new double[] {sx / Math.max(1, n), sy / Math.max(1, n)};
    }

    /** Beside the glass, where the name of a skill can stand; the third number is the way out: -1 left, 1 right. */
    double[] beside(int skill) {
        double sx = 0, sy = 0, n = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (skill(x, y) == skill) {
                    sx += x;
                    sy += y;
                    n++;
                }
        double x = sx / n, y = sy / n, wx = x - ox, wy = look.equals("jug") ? 0 : y - oy;
        double[] out = beside(x, y, wx, wy);
        return out[1] > 9 ? out : beside(x, y, -1, 0); // above there is no room
    }

    private double[] beside(double x, double y, double wx, double wy) {
        double far = Math.max(1e-6, Math.hypot(wx, wy)), apart = look.equals("jug") ? 13 : 7;
        while (x >= 0 && y >= 0 && x < w && y < h && here((int) x, (int) y) != Glass.OUT) {
            x += wx / far;
            y += wy / far;
        }
        return new double[] {x + wx / far * apart, y + wy / far * apart, wx < 0 ? -1 : 1};
    }

    // --- the three of them ---

    private int at(int i, double x, double y) {
        return switch (look) {
            case "window" -> window(i, x, y);
            case "jug" -> jug(i, x, y);
            default -> wing(i, x, -y);
        };
    }

    private int piece(int skill, double far, double bulge) {
        double k = far + bulge;
        return switch (holds[skill]) {
            case 1 -> 0;
            case 2 -> k < 0.62 ? 0 : 1;
            default -> k < 0.42 ? 0 : k < 0.7 ? 1 : 2;
        };
    }

    private int part(double u, double far, double edge) {
        int skill = Mth.clamp((int) u, 0, holds.length - 1);
        if (far > edge) return EDGE + skill;
        return skill * 3 + piece(skill, far, -0.055 * Math.sin((u - (int) u) * Math.PI));
    }

    private int wing(int i, double x, double y) {
        double r = Math.hypot(x, y), a = Math.toDegrees(Math.atan2(y, x));
        if (a <= ANGLE[0] || a >= ANGLE[ANGLE.length - 1]) return OUT;
        double far = r / Math.max(1, smooth(ANGLE, FAR, a));
        out[i] = (float) far;
        if (far >= 1) return OUT;
        int n = holds.length, hind = n == 1 ? 0 : Math.max(1, Math.round(n * 3 / 8f));
        double bend = 18 * Math.pow(Mth.clamp(r / 220, 0, 1.2), 1.5), u;
        if (a < SPLIT && hind > 0) u = Mth.clamp((a - bend * 0.7 + 90) / (SPLIT + 81) * hind, 0, hind - 1e-6);
        else
            u = hind + (n - hind) * Mth.clamp((a + bend * 0.8 - SPLIT - 6) / (90 - SPLIT), n == 1 ? 0 : 1e-6, 1 - 1e-6);
        return part(u, far, 0.93);
    }

    private int window(int i, double x, double y) {
        double r = Math.hypot(x, y) / 106;
        double u = (Math.toDegrees(Math.atan2(x, -y)) + 360) % 360 / 360 * holds.length;
        out[i] = (float) r;
        if (r >= 1.16) return OUT;
        // each part ends in a round arch of stone
        double f = (u - (int) u) * 2 - 1, arch = 0.86 + 0.12 * Math.sqrt(Math.max(0, 1 - f * f));
        if (r >= arch) return FRAME;
        if (r < 0.17) return MIDDLE;
        out[i] = (float) (r / arch);
        return part(u, (r - 0.17) / (arch - 0.17), 2);
    }

    /** Broken once and put together again: the pieces around points that lie evenly over it. */
    private void seeds() {
        int all = 0;
        for (int n : holds) all += n;
        seedX = new double[holds.length * 3];
        seedY = new double[holds.length * 3];
        int k = 0;
        for (int s = 0; s < holds.length; s++)
            for (int n = 0; n < holds[s]; n++, k++) {
                double t = 0.1 + 0.84 * (k + 0.5) / all;
                seedY[s * 3 + n] = t * 224 - 112;
                seedX[s * 3 + n] = smooth(HEIGHT, WIDE, t) * 0.55 * (k % 2 == 0 ? -1 : 1) * (k % 4 < 2 ? 1 : 0.7);
            }
    }

    private int jug(int i, double x, double y) {
        double t = (y + 112) / 224;
        out[i] = (float) (Math.hypot(x, y) / 130);
        if (t < 0 || t >= 1) return OUT;
        double wide = smooth(HEIGHT, WIDE, t);
        if (Math.abs(x) >= wide) return OUT;
        if (t < 0.06 || t > 0.92) return FRAME;
        double nx = x + 5 * Math.sin(y * 0.11) + 1.6 * Math.sin(y * 0.37 + x * 0.1),
                ny = y + 5 * Math.sin(x * 0.09) + 1.6 * Math.sin(x * 0.33);
        double best = 1e9;
        int found = OUT;
        for (int s = 0; s < holds.length; s++)
            for (int n = 0; n < holds[s]; n++) {
                double d = Math.hypot(nx - seedX[s * 3 + n], (ny - seedY[s * 3 + n]) * 1.25);
                if (d >= best) continue;
                best = d;
                found = s * 3 + n;
            }
        return found;
    }

    /** A smooth line through the points that never swings over them. */
    private static double smooth(double[] at, double[] to, double x) {
        int i = 0;
        while (i < at.length - 2 && x >= at[i + 1]) i++;
        double wide = at[i + 1] - at[i], t = Mth.clamp((x - at[i]) / wide, 0, 1);
        double a = slope(at, to, i), b = slope(at, to, i + 1), t2 = t * t, t3 = t2 * t;
        return to[i] * (2 * t3 - 3 * t2 + 1)
                + a * wide * (t3 - 2 * t2 + t)
                + to[i + 1] * (3 * t2 - 2 * t3)
                + b * wide * (t3 - t2);
    }

    private static double slope(double[] at, double[] to, int i) {
        if (i == 0) return (to[1] - to[0]) / (at[1] - at[0]);
        if (i == at.length - 1) return (to[i] - to[i - 1]) / (at[i] - at[i - 1]);
        double a = (to[i] - to[i - 1]) / (at[i] - at[i - 1]), b = (to[i + 1] - to[i]) / (at[i + 1] - at[i]);
        return a * b <= 0 ? 0 : 2 * a * b / (a + b);
    }
}
