package dev.mce.client.sky;

import java.util.stream.IntStream;

/**
 * What stands on every square of a land in the sky (D188), worked out once so that its shader only has to look it up.
 * The land is a cube blown up to a ball; its six sides lie in one picture, three beside each other in two rows.
 *
 * <p>For every square: red the kind of ground and how high anything around it is, green the height of the ground,
 * blue what is built there, alpha the tree over it or how high its house is. See {@code column()} in land.glsl.
 * Below in the same picture for every square: red how far the next gap between two plates is, green how deep its
 * plate sinks, blue how much of the sky it sees.
 */
public final class LandBlocks {
    /** Squares of a town and of a forest. */
    static final int LOT = 10, WOOD = 6;
    /** Steps of the height around a square, and how many squares around are looked at. */
    static final int STEP = 3, REACH = 16;

    static final int SMALL = 1, LARGE = 2, TALL = 3, CHURCH = 4, FIELD = 5, GARDEN = 6, SHIP = 7;
    private static final int CLOUD = 8, ACROSS = 16, ONE = 32, TWO = 64;

    /** @param dots ABGR as in a file: red the kind of ground, green the height, blue towns, alpha 255 without clouds */
    public record Map(int[] dots, int wide, int tall) {
        int at(double x, double y, double z) {
            double l = Math.sqrt(x * x + y * y + z * z);
            int u = (int) Math.floor((Math.atan2(z, x) / (2 * Math.PI) + 0.5) * wide);
            int v = (int) ((0.5 - Math.asin(Math.clamp(y / l, -1, 1)) / Math.PI) * tall);
            return dots[Math.clamp(v, 0, tall - 1) * wide + Math.floorMod(u, wide)];
        }
    }

    private final Map map;
    private final double rough, scale;
    /** Squares from the middle of a side to its edge. */
    final int half;

    private final int[] out, crown;
    /** Mountains this high, and plates this wide, in parts of the radius. */
    private static final double HIGH = 20, PLATE = 0.31;
    /** Steps for one block in the way to the next gap. */
    static final int FINE = 8;

    private LandBlocks(Map map, double radius, double rough) {
        this.map = map;
        this.rough = rough;
        half = half(radius);
        scale = half * 4 / Math.PI;
        out = new int[wide() * tall()];
        crown = new int[out.length / 2];
    }

    /** So many squares that a town never lies over an edge of the cube. */
    static int half(double radius) {
        return Math.max(LOT, (int) (radius * Math.PI / 4 / LOT) * LOT);
    }

    int wide() {
        return half * 6;
    }

    int tall() {
        return half * 8;
    }

    int[] dots() {
        return out;
    }

    public static LandBlocks of(Map map, double radius, double rough) {
        LandBlocks b = new LandBlocks(map, radius, rough);
        IntStream.range(0, 6 * 2 * b.half).parallel().forEach(row -> {
            for (int x = -b.half; x < b.half; x++) b.square(row / (2 * b.half), x, row % (2 * b.half) - b.half);
        });
        IntStream.range(0, 6 * 2 * b.half).parallel().forEach(row -> {
            for (int x = -b.half; x < b.half; x++) b.broken(row / (2 * b.half), x, row % (2 * b.half) - b.half);
        });
        b.around();
        return b;
    }

    private int index(int side, int x, int y) {
        return (side / 3 * 2 * half + y + half) * wide() + side % 3 * 2 * half + x + half;
    }

    /** The dot of the map under a place of a side, counted in squares from its middle. */
    private int under(int side, double x, double y) {
        double a = Math.tan(x / scale), b = Math.tan(y / scale), m = side % 2 == 0 ? -1 : 1;
        return switch (side / 2) {
            case 0 -> map.at(m, a, b);
            case 1 -> map.at(a, m, b);
            default -> map.at(a, b, m);
        };
    }

    private static int kind(int dot) {
        return dot >> 4 & 15;
    }

    private int height(int dot) {
        int k = kind(dot);
        return k < 3 || k == 11 ? 0 : 1 + (int) ((dot >> 8 & 255) / 255.0 * HIGH * rough);
    }

    private static double town(int dot) {
        return (dot >> 16 & 255) / 255.0;
    }

    private void square(int side, int x, int y) {
        int dot = under(side, x + 0.5, y + 0.5), kind = kind(dot), top = height(dot), form = 0, more = 0, high = 0;
        int lx = Math.floorDiv(x, LOT), ly = Math.floorDiv(y, LOT);
        int mid = town(dot) > 0.03 ? under(side, (lx + 0.5) * LOT, (ly + 0.5) * LOT) : 0;
        if (town(mid) > 0.07 && kind(mid) > 2) {
            top = height(mid); // a lot is flat
            int seed = lx * 7919 + ly * 104729 + side * 15485863;
            form = built(seed, town(mid));
            int px = x - lx * LOT - 2, py = y - ly * LOT - 2;
            boolean lot = px >= 0 && py >= 0, across = lot && dice(seed, 1) < 0.5;
            if (across) more |= ACROSS;
            int tall = (int) (dice(seed, 3) * 3 * Math.min(1, rough));
            if (form == TALL) more |= tall * ONE;
            else more |= (dice(seed, 4) < 0.4 ? ONE : 0) | (dice(seed, 5) < 0.8 ? TWO : 0);
            if (form == GARDEN) high = tree(px - 4, py - 4, seed);
            else if (px == 0 && py == 0) high = 4;
            else if (lot && form < FIELD && Math.min(px, py) > 0)
                high = form == CHURCH ? 14 : form == TALL ? 10 + 3 * tall : form == LARGE ? 10 : 7;
        } else if (kind < 2 && dice(lx * 7919 + ly * 104729 + side * 15485863, 11) < 0.035 && calm(side, lx, ly)) {
            int seed = lx * 7919 + ly * 104729 + side * 15485863;
            form = SHIP;
            high = 9;
            if (dice(seed, 12) < 0.5) more |= ACROSS;
        } else {
            double much = switch (kind) {
                case 3 -> 0.10;
                case 8 -> 0.07;
                case 10 -> top < 6 ? 0.10 : 0;
                case 11 -> 0.05;
                case 4 -> 0.09;
                case 5 -> 0.72;
                case 6 -> 0.85;
                case 12 -> 0.62;
                default -> 0;
            };
            int cx = Math.floorDiv(x, WOOD), cy = Math.floorDiv(y, WOOD), seed = cx * 7919 + cy * 104729 + side * 15485863 + 77;
            if (dice(seed, 9) < much)
                high = tree(x - cx * WOOD - (dice(seed, 3) < 0.5 ? 2 : 3), y - cy * WOOD - (dice(seed, 4) < 0.5 ? 2 : 3), seed);
        }
        if (cloudy(side, x, y)) more |= CLOUD;
        int i = index(side, x, y);
        out[i] = kind << 4 | Math.min(top, 255) << 8 | (form | more) << 16 | high << 24;
        crown[i] = top + (form == 0 || form == GARDEN ? high > 0 ? 9 : 0 : high);
    }

    /** Only water where a ship is. */
    private boolean calm(int side, int lx, int ly) {
        for (int k = 0; k < 9; k++) if (kind(under(side, (lx + k % 3 * 0.5) * LOT, (ly + k / 3 * 0.5) * LOT)) > 1) return false;
        return true;
    }

    /** Where the plates of the ground part when the land breaks. */
    private void broken(int side, int x, int y) {
        double a = Math.tan((x + 0.5) / scale), b = Math.tan((y + 0.5) / scale), m = side % 2 == 0 ? -1 : 1;
        double l = Math.sqrt(a * a + b * b + 1) * PLATE;
        double[] p = side / 2 == 0 ? new double[] {m, a, b} : side / 2 == 1 ? new double[] {a, m, b} : new double[] {a, b, m};
        for (int i = 0; i < 3; i++) p[i] = p[i] / l + 40;
        double[] near = null;
        double least = 9, way = 9;
        double[][] all = new double[27][];
        for (int k = 0; k < 27; k++) {
            int[] g = {(int) p[0] + k % 3 - 1, (int) p[1] + k / 3 % 3 - 1, (int) p[2] + k / 9 - 1};
            int seed = g[0] * 7919 + g[1] * 104729 + g[2] * 15485863;
            double[] to = {g[0] + dice(seed, 1) - p[0], g[1] + dice(seed, 2) - p[1], g[2] + dice(seed, 3) - p[2], dice(seed, 4)};
            double far = to[0] * to[0] + to[1] * to[1] + to[2] * to[2];
            all[k] = to;
            if (far < least) {
                least = far;
                near = to;
            }
        }
        for (double[] to : all) {
            if (to == near) continue;
            double s = 0, d = 0;
            for (int i = 0; i < 3; i++) {
                s += (to[i] - near[i]) * (to[i] - near[i]);
                d += (to[i] - near[i]) * (to[i] + near[i]) / 2;
            }
            way = Math.min(way, d / Math.sqrt(s));
        }
        int seed = Math.floorDiv(x, 2) * 7919 + Math.floorDiv(y, 2) * 104729 + side * 31;
        double blocks = Math.max(0, way * PLATE * scale + (dice(seed, 21) - 0.5) * 1.1);
        out[index(side, x, y) + out.length / 2] =
                0xFF000000 | (int) (near[3] * 4) << 8 | (int) Math.min(255, blocks * FINE) | open(side, x, y) << 16;
    }

    /** Valleys between mountains and streets between houses get less light. */
    private int open(int side, int x, int y) {
        int own = out[index(side, x, y)] >> 8 & 255;
        double sum = 0;
        for (int k = 0; k < 16; k++) {
            int far = k < 8 ? 3 : 7;
            int dx = (int) Math.round(Math.cos(k * Math.PI / 4) * far), dy = (int) Math.round(Math.sin(k * Math.PI / 4) * far);
            int at = index(side, Math.clamp(x + dx, -half, half - 1), Math.clamp(y + dy, -half, half - 1));
            sum += Math.clamp((double) (crown[at] - own) / far, 0, 1.5);
        }
        return (int) (255 * Math.max(0, 1 - sum / 16));
    }

    /** What stands on a lot; in the middle of a town there are more houses, and taller ones. */
    private static int built(int seed, double town) {
        double q = dice(seed, 6);
        if (dice(seed, 7) > 0.45 + town * 1.1) return q < 0.45 ? FIELD : GARDEN;
        if (q < 0.07) return CHURCH;
        if (town > 0.5 && q < 0.30 + town * 0.35) return TALL;
        return q < 0.62 ? LARGE : SMALL;
    }

    /** Where a square is from the trunk of a tree and how tall it is, in one number; 0 when it is not under the tree. */
    private static int tree(int x, int y, int seed) {
        if (Math.max(Math.abs(x), Math.abs(y)) > 2) return 0;
        return 1 + x + 2 + 5 * (y + 2) + 25 * (int) (dice(seed, 2) * 3);
    }

    private boolean cloudy(int side, int x, int y) {
        int cx = Math.floorDiv(x, 3), cy = Math.floorDiv(y, 3), seed = side * 31;
        double clear = (under(side, cx * 3 + 1.5, cy * 3 + 1.5) >>> 24) / 255.0;
        double wild = dice(cx * 7919 + cy * 104729 + seed, 1)
                + dice(Math.floorDiv(cx, 2) * 7919 + Math.floorDiv(cy, 2) * 104729 + seed, 2);
        return 1 - clear + 0.34 * (wild - 1) > 0.97;
    }

    /** The same number from 0 to 1 for the same place. */
    static double dice(int seed, int which) {
        int h = seed * 0x9E3779B1 + which * 0x85EBCA6B;
        h = (h ^ h >>> 15) * 0x2C1B3C6D;
        h = (h ^ h >>> 12) * 0x297A2D39;
        return (h ^ h >>> 15) * 0x1p-32 + 0.5;
    }

    /** The highest thing near every square, so that a ray can leave out the air above it. */
    private void around() {
        int edge = 0;
        for (int side = 0; side < 6; side++)
            for (int y = -half; y < half; y++)
                for (int x = -half; x < half; x++)
                    if (Math.max(Math.abs(x), Math.abs(y)) >= half - REACH - 1) edge = Math.max(edge, crown[index(side, x, y)]);
        int most = edge;
        IntStream.range(0, 6).parallel().forEach(side -> {
            int n = 2 * half;
            int[] rows = new int[n * n];
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++) {
                    int m = 0;
                    for (int k = Math.max(0, x - REACH); k <= Math.min(n - 1, x + REACH); k++) m = Math.max(m, crown[index(side, k - half, y - half)]);
                    rows[y * n + x] = m;
                }
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++) {
                    int m = Math.min(Math.min(x, y), n - 1 - Math.max(x, y)) <= REACH ? most : 0;
                    for (int k = Math.max(0, y - REACH); k <= Math.min(n - 1, y + REACH); k++) m = Math.max(m, rows[k * n + x]);
                    out[index(side, x - half, y - half)] |= Math.min(15, (m + STEP - 1) / STEP);
                }
        });
    }
}
