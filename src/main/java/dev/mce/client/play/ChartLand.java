package dev.mce.client.play;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.InflaterInputStream;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;

/** A square of the land from above, as the server knows it for this player (D106). One unit is one cell. */
public final class ChartLand {
    /** Colours of the ground below what grows on it. */
    private static final int EARTH = 0x7A5638, STONE = 0x6E6E72;

    public final int x0, z0, step, cells;
    /** Height of each cell over the floor, 0 where nothing is known. */
    final float[] high;

    final int[] color;
    /** Depth of the water in blocks. */
    final int[] wet;
    /** How high the crown of a tree is over the ground, in units; its colour is {@link #leaf}. */
    final float[] crown;

    final int[] leaf;
    /** Height of the ground in blocks. */
    public final int[] real;

    private int base = Integer.MAX_VALUE;
    private final float tall;
    private final boolean flat;

    public ChartLand(String packed, int x0, int z0, int step, int size, boolean flat) {
        this.x0 = x0;
        this.z0 = z0;
        this.step = step;
        this.flat = flat;
        cells = size / step;
        int n = cells * cells;
        high = new float[n];
        color = new int[n];
        wet = new int[n];
        real = new int[n];
        crown = new float[n];
        leaf = new int[n];
        int[] up = new int[n];
        byte[] raw = new byte[n * 4];
        try (var in = new InflaterInputStream(
                new ByteArrayInputStream(Base64.getDecoder().decode(packed)))) {
            in.readNBytes(raw, 0, raw.length);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        for (int i = 0; i < n; i++) {
            int c = raw[i * 4 + 2] & 0x3F;
            if (c == 0) continue;
            real[i] = (raw[i * 4] << 8) | (raw[i * 4 + 1] & 0xFF);
            color[i] = 0xFF000000 | air(MapColor.byId(c), raw[i * 4 + 2] >> 6 & 3);
            wet[i] = Math.max(0, raw[i * 4 + 3]);
            up[i] = Math.max(0, -raw[i * 4 + 3]);
            real[i] -= up[i];
            base = Math.min(base, real[i] - wet[i] / 3);
        }
        tall = (float) (1.3 / step * Math.pow(step / 2.0, 0.55));
        for (int i = 0; i < n; i++)
            if (up[i] > 0) {
                leaf[i] = color[i];
                crown[i] = flat ? 1 : up[i] * tall;
            }
        if (!flat) round();
        for (int i = 0; i < n; i++) if (up[i] > 0) color[i] = under(i % cells, i / cells);
        for (int z = 0; z < cells; z++) for (int x = 0; x < cells; x++) high[z * cells + x] = flat ? 0 : rise(x, z);
    }

    /** A crown is lower at its rim, and no single leaf stands out. */
    private void round() {
        float[] was = crown.clone();
        for (int z = 0; z < cells; z++)
            for (int x = 0; x < cells; x++) {
                int i = z * cells + x;
                if (was[i] == 0) continue;
                float all = 0;
                int trees = 0;
                for (int k = 0; k < 9; k++) {
                    int a = x + k % 3 - 1, b = z + k / 3 - 1;
                    if (a < 0 || b < 0 || a >= cells || b >= cells || was[b * cells + a] == 0) continue;
                    all += was[b * cells + a];
                    trees++;
                }
                crown[i] = (was[i] * 0.4f + all / trees * 0.6f) * (0.62f + 0.38f * trees / 9);
            }
    }

    private static final int[] GRASS = {0x76A34C, 0xA79C4E, 0x6E9468, 0x58A63A},
            LEAF = {0x437A32, 0x7C7A34, 0x3F6B4A, 0x2F7A26};

    /** Grass and leaves are different where it is dry, cold or lush. */
    private static int air(MapColor c, int air) {
        if (c == MapColor.GRASS) return GRASS[air];
        return c == MapColor.PLANT ? LEAF[air] : tone(c);
    }

    /** Colours of the game's own map, but as the blocks themselves look. */
    private static int tone(MapColor c) {
        if (c == MapColor.WATER) return 0x3F74C6;
        if (c == MapColor.PLANT) return 0x4C7F38;
        if (c == MapColor.GRASS) return 0x86AC55;
        if (c == MapColor.STONE) return 0x84868C;
        if (c == MapColor.SNOW) return 0xEFF4FA;
        if (c == MapColor.SAND) return 0xE4D8A6;
        return c.col;
    }

    /** This place of the world is on it. */
    boolean has(Vec3 at) {
        int wide = cells * step;
        return at.x >= x0 && at.z >= z0 && at.x < x0 + wide && at.z < z0 + wide;
    }

    /** A place of the world here, or the nearest one that is on it. */
    Vec3 near(Vec3 at) {
        int wide = cells * step - 1;
        return spot(Mth.clamp(at.x, x0, x0 + wide), Mth.clamp(at.z, z0, z0 + wide));
    }

    public boolean known(int x, int z) {
        return x >= 0 && z >= 0 && x < cells && z < cells && color[z * cells + x] != 0;
    }

    /** The colour of the ground below a tree: that of the nearest open ground. */
    private int under(int x, int z) {
        for (int d = 1; d < 7; d++)
            for (int i = -d; i <= d; i++)
                for (int k = 0; k < 4; k++) {
                    int a = x + (k == 0 ? i : k == 1 ? i : k == 2 ? -d : d), b = z + (k == 0 ? -d : k == 1 ? d : i);
                    if (known(a, b) && leaf[b * cells + a] == 0 && wet[b * cells + a] == 0) return color[b * cells + a];
                }
        return 0xFF000000 | tone(MapColor.GRASS);
    }

    /** Trees do not hide what stands here. */
    public void clear(double wx, double wz) {
        int u = Mth.floor((wx - x0) / step), v = Mth.floor((wz - z0) / step), r = Math.max(2, cells / 26);
        for (int z = Math.max(0, v - r); z <= Math.min(cells - 1, v + r); z++)
            for (int x = Math.max(0, u - r); x <= Math.min(cells - 1, u + r); x++)
                if ((x - u) * (x - u) + (z - v) * (z - v) <= r * r) leaf[z * cells + x] = 0;
        for (int i = 0; i < leaf.length; i++) if (leaf[i] == 0) crown[i] = 0;
    }

    /** Over the land and what grows on it. */
    float top(int x, int z) {
        return x < 0 || z < 0 || x >= cells || z >= cells ? 0 : high[z * cells + x] + crown[z * cells + x];
    }

    boolean tree(int x, int z) {
        return x >= 0 && z >= 0 && x < cells && z < cells && leaf[z * cells + x] != 0;
    }

    /** The land goes down to where it is not known yet. */
    private float rise(int x, int z) {
        if (!known(x, z)) return 0;
        int near = 5;
        for (int d = 1; d < 5 && near == 5; d++)
            for (int i = -d; i <= d && near == 5; i++)
                if (dark(x + i, z - d) || dark(x + i, z + d) || dark(x - d, z + i) || dark(x + d, z + i)) near = d;
        float h = 3 + (real[z * cells + x] - base) * tall;
        return h * new float[] {0, 0.3f, 0.6f, 0.82f, 0.94f, 1}[near];
    }

    /** Not known, though it is on the map. */
    private boolean dark(int x, int z) {
        return x >= 0 && z >= 0 && x < cells && z < cells && color[z * cells + x] == 0;
    }

    /** A point of another piece of land here: the same place and the same height of the world. */
    public Vec3 from(Vec3 at, ChartLand was) {
        double y = at.y;
        if (!flat && base != Integer.MAX_VALUE && was.base != Integer.MAX_VALUE)
            y = 3 + ((at.y - 3) / was.tall + was.base - base) * tall;
        return new Vec3((was.x0 + at.x * was.step - x0) / step, y, (was.z0 + at.z * was.step - z0) / step);
    }

    float at(int x, int z) {
        return x < 0 || z < 0 || x >= cells || z >= cells ? 0 : high[z * cells + x];
    }

    /** A place of the world here; it stands on the land. */
    public Vec3 spot(double x, double z) {
        double u = (x - x0) / step, v = (z - z0) / step;
        return new Vec3(u, at(Mth.floor(u), Mth.floor(v)), v);
    }

    /** What is under the grass at a depth in units. */
    static int below(float depth) {
        return depth < 1.6f ? EARTH : STONE;
    }

    static int shade(int rgb, float by) {
        int r = Math.min(255, (int) ((rgb >> 16 & 255) * by)),
                g = Math.min(255, (int) ((rgb >> 8 & 255) * by)),
                b = Math.min(255, (int) ((rgb & 255) * by));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** The same for the same cell: -1 to 1. */
    static float noise(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 1023) / 511.5f - 1;
    }
}
