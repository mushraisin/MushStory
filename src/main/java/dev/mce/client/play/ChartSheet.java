package dev.mce.client.play;

import net.minecraft.util.Mth;

/** A map that is drawn on a sheet: with ink on paper, or with light in the dark (D106). */
final class ChartSheet {
    private static final int PAPER = 0xD8BE8A, INK = 0x4A3220, BROWN = 0xA8804C, SEA = 0x9FB0A0, WOOD = 0x6E7A40;
    private static final int GLASS = 0x0B1226, LINE = 0x3E7FD8, COAST = 0x9AD0FF;
    private static final float EDGE = 0.3f;

    private ChartSheet() {}

    /** How high it is, in steps of lines; water is below all. */
    private static int level(ChartLand l, int x, int z, int every) {
        int i = z * l.cells + x;
        return l.wet[i] > 0 ? Integer.MIN_VALUE : Math.floorDiv(l.real[i], every);
    }

    private interface Edge {
        /** @param coast water is on one side */
        void draw(float x0, float z0, float x1, float z1, boolean coast);
    }

    /** Every edge between two cells that are not equally high. */
    private static void edges(ChartLand l, int every, Edge to) {
        float w = 0.16f;
        for (int z = 0; z < l.cells; z++)
            for (int x = 0; x < l.cells; x++) {
                if (!l.known(x, z)) continue;
                int a = level(l, x, z, every);
                if (l.known(x + 1, z)) {
                    int b = level(l, x + 1, z, every);
                    if (a != b) to.draw(x + 1 - w, z - w, x + 1 + w, z + 1 + w, Math.min(a, b) == Integer.MIN_VALUE);
                }
                if (l.known(x, z + 1)) {
                    int b = level(l, x, z + 1, every);
                    if (a != b) to.draw(x - w, z + 1 - w, x + 1 + w, z + 1 + w, Math.min(a, b) == Integer.MIN_VALUE);
                }
            }
    }

    static void paper(ChartMesh m, ChartLand l) {
        int n = l.cells;
        for (int z = -3; z < n + 3; z++)
            for (int x = -3; x < n + 3; x++) {
                int out = Math.max(Math.max(-x, x - n + 1), Math.max(-z, z - n + 1));
                if (out > 1 && ChartLand.noise(x / 2, z / 2) > 3 - out) continue; // the edge is torn
                float by = 1 + 0.035f * ChartLand.noise(x, z) + 0.03f * ChartLand.noise(x / 9, z / 7);
                by *= 1 - 0.13f * Mth.clamp((Math.max(out, 0) + 3 - Math.min(3, inner(x, z, n))) / 6f, 0, 1);
                int c = PAPER;
                if (l.known(x, z) && l.wet[z * n + x] > 0) c = SEA;
                m.flat(x, z, x + 1, z + 1, EDGE, ChartLand.shade(c, by));
            }
        for (int z = 0; z < n; z++)
            for (int x = 0; x < n; x++) {
                if (!l.known(x, z)) continue;
                int wet = l.wet[z * n + x];
                if (wet > 0 && z % 4 == 0 && Math.floorMod(x + z * 3, 11) < 6)
                    m.flat(x, z + 0.4f, x + 1, z + 0.62f, EDGE + 0.02f, 0x6F8478);
                if (l.tree(x, z) && Math.floorMod(x + z / 5 % 2 * 2, 5) == 2 && z % 5 == 2) tree(m, x, z);
            }
        edges(
                l,
                6,
                (x0, z0, x1, z1, coast) -> m.flat(x0, z0, x1, z1, EDGE + (coast ? 0.05f : 0.03f), coast ? INK : BROWN));
        for (int i = 0; i < 2; i++) { // a line around, and one more
            float d = i == 0 ? 0.6f : 1.5f, w = i == 0 ? 0.3f : 0.14f;
            m.flat(d, d, n - d, d + w, EDGE + 0.06f, INK);
            m.flat(d, n - d - w, n - d, n - d, EDGE + 0.06f, INK);
            m.flat(d, d, d + w, n - d, EDGE + 0.06f, INK);
            m.flat(n - d - w, d, n - d, n - d, EDGE + 0.06f, INK);
        }
    }

    private static int inner(int x, int z, int n) {
        return Math.max(0, Math.min(Math.min(x, n - 1 - x), Math.min(z, n - 1 - z)));
    }

    private static void tree(ChartMesh m, int x, int z) {
        float y = EDGE + 0.08f;
        m.flat(x + 0.35f, z - 1.6f, x + 0.65f, z - 1.2f, y, WOOD);
        m.flat(x, z - 1.2f, x + 1, z - 0.6f, y, WOOD);
        m.flat(x - 0.4f, z - 0.6f, x + 1.4f, z, y, WOOD);
        m.flat(x + 0.35f, z, x + 0.65f, z + 0.5f, y, INK);
    }

    static void night(ChartMesh m, ChartLand l) {
        int n = l.cells;
        for (int z = 0; z < n; z++)
            for (int x = 0; x < n; x++) {
                int c = GLASS;
                float by = 1 + 0.08f * ChartLand.noise(x, z);
                if (l.known(x, z)) {
                    int i = z * n + x;
                    c = l.wet[i] > 0 ? 0x16306A : l.tree(x, z) ? 0x14283A : 0x141C34;
                }
                m.flat(x, z, x + 1, z + 1, EDGE, ChartLand.shade(c, by));
                if (l.color[z * n + x] == 0 && ChartLand.noise(x * 3, z * 7) > 0.985f)
                    m.flat(x + 0.35f, z + 0.35f, x + 0.65f, z + 0.65f, EDGE + 0.05f, 0x9FC4FF, 170, true);
            }
        edges(
                l,
                5,
                (x0, z0, x1, z1, coast) -> m.flat(
                        x0, z0, x1, z1, EDGE + (coast ? 0.05f : 0.03f), coast ? COAST : LINE, coast ? 230 : 130, true));
        m.frame("deepslate_tiles", 0xA8B0D0);
    }
}
