package dev.mce.client.play;

import java.util.List;
import java.util.Random;

/**
 * A bronze ring with signs cut into it, seen from the front (D158). It is painted from heights with the lamps of the door
 * and the shadows on it (tools/code_door.py), so it belongs to the picture and still turns smoothly.
 */
final class RingFace {
    /** From one sign to the next, along the ring. */
    static final int STEP = 30;

    /** Half as high as it is seen. */
    static final int RADIUS = 46;

    private static final int[][] BRASS = ramp("201212 442818 704820 A0702E CC9C48 EECC78 FFF6CE");
    private static final int[][] NIGHT = ramp("060810 0D111F 161D30 222C44 364462 607294 B0C2DC");
    private static final int[][] PATINA = ramp("0A1A1C 163030 264C46 3C6A5E 5C8A78 86AC96 BED4C0");

    /** x, y, height, red, green, blue; from the middle of the lock: the moon and the lantern. */
    private static final double[][] LAMPS = {{-330, -420, 420, 0.74, 0.98, 1.5}, {252, -56, 78, 2.1, 1.46, 0.82}};

    private static final double[] DARK = {0.2, 0.24, 0.4};
    private static final double OVER = 14; // so far it stands out of the door

    /** How much of both lamps comes to each dot of all rings, and how deep it lies: red, green, blue. */
    record Shade(int width, int[] dots) {
        double of(int x, int y, int shift) {
            return (dots[y * width + Math.min(x, width - 1)] >> shift & 255) / 255.0;
        }
    }

    final int width;
    private final List<boolean[][]> signs;
    /** Scratches and spots, laid around the ring. */
    private final float[] worn;

    private final int large, left, from;
    private final Shade shade;
    private final boolean[] green;

    /**
     * @param left where it begins, from the middle of the lock
     * @param from the same in the picture of the shadows
     */
    RingFace(int width, List<boolean[][]> signs, int left, int from, Shade shade, long seed) {
        this.width = width;
        this.signs = signs;
        this.left = left;
        this.from = from;
        this.shade = shade;
        int most = 3;
        for (boolean[][] s : signs)
            while (most > 1 && (s.length * most > STEP - 3 || s[0].length * most > width - 10)) most--;
        large = most;
        Random random = new Random(seed);
        worn = worn(random);
        green = green(random);
    }

    private static int[][] ramp(String tones) {
        String[] each = tones.split(" ");
        int[][] out = new int[7][];
        for (int i = 0; i < 7; i++) {
            int c = Integer.parseInt(each[i], 16);
            out[i] = new int[] {c >> 16 & 255, c >> 8 & 255, c & 255};
        }
        return out;
    }

    private float[] worn(Random random) {
        int high = signs.size() * STEP;
        float[] out = new float[high * width];
        for (int i = 0; i < out.length; i++) out[i] = (float) random.nextGaussian() * 0.02f;
        for (int n = signs.size() * 7; n > 0; n--) {
            double x = random.nextInt(width), y = random.nextInt(high), lean = random.nextGaussian() * 0.5;
            for (int k = random.nextInt(10) + 4; k > 0; k--, x += Math.cos(lean), y += Math.sin(lean)) {
                if (x >= width) break;
                out[Math.floorMod((int) y, high) * width + (int) x] += 0.09f;
                out[Math.floorMod((int) y + 1, high) * width + (int) x] -= 0.06f;
            }
        }
        return out;
    }

    /** Where the bronze has turned green, mostly along the seams. */
    private boolean[] green(Random random) {
        int high = signs.size() * STEP;
        boolean[] out = new boolean[high * width];
        for (int n = signs.size() * width / 9; n > 0; n--) {
            int x = random.nextInt(width), y = random.nextInt(signs.size()) * STEP + STEP / 2 + random.nextInt(7) - 3;
            for (int k = random.nextInt(9) + 2; k > 0; k--) {
                if (x >= 0 && x < width) out[Math.floorMod(y, high) * width + x] = true;
                x += random.nextInt(3) - 1;
                y += random.nextInt(3) - 1;
            }
        }
        return out;
    }

    /**
     * @param at the sign that looks at the player, with parts between two of them
     * @param more light for the one the player holds, 1 as usual
     */
    int[] paint(double at, float more) {
        int high = 2 * RADIUS, n = width * high;
        double[] up = new double[n], tone = new double[n];
        int[][][] ink = new int[n][][];
        for (int y = 0, i = 0; y < high; y++) {
            double turn = Math.asin(Math.clamp((y + 0.5 - RADIUS) / RADIUS, -1, 1)), cos = Math.cos(turn);
            double around = turn * RADIUS + at * STEP;
            int k = (int) Math.floor(around / STEP + 0.5);
            double off = around - k * STEP;
            boolean[][] sign = signs.get(Math.floorMod(k, signs.size()));
            int row = (int) Math.floor(off + sign.length * large / 2.0), begin = (width - sign[0].length * large) / 2;
            int line = Math.floorMod((int) Math.floor(around), signs.size() * STEP) * width;
            boolean seam = Math.abs(off) > STEP / 2.0 - 1.5, edge = Math.abs(off) > STEP / 2.0 - 2.5;
            for (int x = 0; x < width; x++, i++) {
                int side = Math.min(x, width - 1 - x);
                up[i] = 9 * cos - (seam ? 2.2 : 0) - Math.max(0, 2.5 - side) * 1.1;
                tone[i] = worn[line + x] + (seam ? -0.12 : edge || side == 3 ? 0.07 : 0);
                ink[i] = green[line + x] ? PATINA : BRASS;
                if (cut(sign, row, x - begin)) {
                    up[i] -= 2.4;
                    tone[i] -= 0.26;
                    ink[i] = NIGHT;
                } else if (Math.abs(off) < 1.2 && side >= 6 && side < 8) up[i] -= 1.6; // small dots beside the sign
            }
        }
        int[] out = new int[n];
        for (int y = 0, i = 0; y < high; y++) for (int x = 0; x < width; x++, i++) out[i] = lit(up, tone, ink, x, y, more);
        return out;
    }

    private boolean cut(boolean[][] sign, int y, int x) {
        return y >= 0 && x >= 0 && y < sign.length * large && x < sign[0].length * large && sign[y / large][x / large];
    }

    private int lit(double[] up, double[] tone, int[][][] ink, int x, int y, float more) {
        int i = y * width + x, high = 2 * RADIUS;
        double gx = (up[y * width + Math.min(width - 1, x + 1)] - up[y * width + Math.max(0, x - 1)]) / 2;
        double gy = (up[Math.min(high - 1, y + 1) * width + x] - up[Math.max(0, y - 1) * width + x]) / 2;
        gx = Math.clamp(gx, -2.2, 2.2);
        gy = Math.clamp(gy, -2.2, 2.2);
        double n = Math.sqrt(gx * gx + gy * gy + 1);
        double[] sum = new double[3];
        double close = shade.of(from + x, y, 0) * 0.9;
        for (int c = 0; c < 3; c++) sum[c] = ink[i][1][c] * DARK[c] * (1 - close) * more;
        for (int k = 0; k < 2; k++) {
            double[] l = LAMPS[k];
            double falls = shade.of(from + x, y, 16 - 8 * k) * more;
            double dx = l[0] - left - x, dy = l[1] + RADIUS - y, dz = l[2] - OVER - up[i];
            double far = Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= far;
            dy /= far;
            dz /= far;
            double lean = -gx * dx - gy * dy + dz, much = Math.clamp(lean / n, 0, 1) * falls;
            double shine = Math.clamp((lean + 1) / (n * Math.sqrt(dx * dx + dy * dy + (dz + 1) * (dz + 1))), 0, 1);
            double v = much * (1 - close * 0.8)
                    + tone[i] * Math.min(1, much * 2.2)
                    + 0.56 * Math.pow(shine, 38) * falls;
            v = Math.clamp(v * 1.05, 0, 0.99);
            int[] own = ink[i][(int) (v * 7)];
            for (int c = 0; c < 3; c++) sum[c] += own[c] * Math.min(1, v * 3.2) * l[3 + c];
        }
        int color = 0xFF;
        for (double c : sum) color = color << 8 | (int) Math.min(255, c);
        return color;
    }
}
