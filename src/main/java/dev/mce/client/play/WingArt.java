package dev.mce.client.play;

import java.util.Arrays;
import net.minecraft.util.Mth;

/**
 * The large wing of the moth as dots (D141): metal between panes, and what each pane shows. It is painted only when
 * something in it changes; what moves all the time is done on the graphics card.
 */
final class WingArt {
    /** So many dots high. */
    static final int TALL = 132;

    static final byte NONE = 0, PANE = 1, VEIN = 2, RIM = 3, STUD = 4;

    private static final int[] METAL = {0x0A1222, 0x142440, 0x24406A, 0x3C669C, 0x68A0D4, 0xA8D8F8, 0xF0FCFF},
            GOLD = {0x4A2A16, 0x94581E, 0xE0A03C, 0xFFE28A, 0xFFFBE0};

    /** What is in a pane. */
    static final class Pane {
        Object of;
        int color;
        /** From 0 to 1: the light goes over it from its middle. */
        float filled;

        float fresh = 1;
        /** The memory as dots, {@code wide} in a row; null without one. */
        int[] picture;

        int wide, high;
    }

    final Glass glass;
    final int w, h;
    /** What each dot is made of. */
    final byte[] kind;
    /** Colours with alpha, and what light each dot lets through. */
    final int[] art, light;

    final Pane[] panes;
    /** How much each skill is looked at, 0 to 1. */
    final float[] near;

    private final int[] metal;
    private final int[][] box;
    private final double[][] middle;

    WingArt(int[] holds) {
        glass = new Glass("wing", holds, TALL / 330.0);
        w = glass.w;
        h = glass.h;
        kind = new byte[w * h];
        art = new int[w * h];
        light = new int[w * h];
        metal = new int[w * h];
        panes = new Pane[holds.length * 3];
        near = new float[holds.length];
        box = new int[panes.length][];
        middle = new double[panes.length][3];
        kinds();
        boxes();
        metal();
    }

    private byte at(int x, int y) {
        return x < 0 || y < 0 || x >= w || y >= h ? NONE : kind[y * w + x];
    }

    private void kinds() {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = glass.here(x, y);
                if (c == Glass.OUT) continue;
                boolean edge = false;
                for (int i = 0; i < 4 && !edge; i++) edge = glass.here(x + (i % 2 * 2 - 1) * (i / 2), y + (i % 2 * 2 - 1) * (1 - i / 2)) == Glass.OUT;
                boolean vein = c != glass.here(x + 1, y) && glass.here(x + 1, y) != Glass.OUT
                        || c != glass.here(x, y + 1) && glass.here(x, y + 1) != Glass.OUT;
                kind[y * w + x] = edge ? RIM : vein ? VEIN : PANE;
            }
        // where three veins meet there is a stud
        for (int y = 2; y < h - 2; y++)
            for (int x = 2; x < w - 2; x++) {
                if (at(x, y) != VEIN) continue;
                int[] seen = {Glass.OUT, Glass.OUT, Glass.OUT};
                int n = 0;
                for (int i = 0; i < 4; i++) {
                    int c = glass.here(x + i % 2, y + i / 2);
                    if (c == Glass.OUT || c == seen[0] || c == seen[1] || c == seen[2]) continue;
                    if (n < 3) seen[n++] = c;
                }
                if (n < 3 || Math.hypot(x - glass.ox, y - glass.oy) < 12) continue;
                boolean alone = true;
                for (int dy = -5; dy <= 5 && alone; dy++) for (int dx = -5; dx <= 5; dx++) alone &= at(x + dx, y + dy) != STUD;
                if (!alone) continue;
                for (int i = 0; i < 4; i++) kind[(y + i / 2) * w + x + i % 2] = STUD;
            }
    }

    private void boxes() {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = glass.here(x, y);
                if (c < 0 || c >= Glass.MIDDLE) continue;
                int[] b = box[c] == null ? box[c] = new int[] {x, y, x + 1, y + 1} : box[c];
                b[0] = Math.min(b[0], x);
                b[1] = Math.min(b[1], y);
                b[2] = Math.max(b[2], x + 1);
                b[3] = Math.max(b[3], y + 1);
                middle[c][0] += x + 0.5;
                middle[c][1] += y + 0.5;
                middle[c][2]++;
            }
        for (double[] m : middle) {
            m[0] /= Math.max(1, m[2]);
            m[1] /= Math.max(1, m[2]);
        }
    }

    /** Where the middle of a pane is, in dots from the left upper corner. */
    double[] middle(int pane) {
        return middle[pane];
    }

    private double far(int x, int y) {
        return Math.hypot(x - glass.ox, y - glass.oy) / h;
    }

    /** Metal with light from the left above; near the body the glow of the moth runs through it. */
    private void metal() {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                byte k = kind[i];
                if (k == NONE || k == PANE) continue;
                if (k == STUD) {
                    boolean left = at(x - 1, y) != STUD, top = at(x, y - 1) != STUD;
                    metal[i] = GOLD[left && top ? 4 : left || top ? 3 : 1];
                    continue;
                }
                // a rim looks up or down as a whole, so that a slanting line is not broken into dots
                double way = (glass.oy - y) / (double) h - (x - glass.ox) / (double) w * 0.35;
                double t = (k == RIM ? 2.7 + 1.6 * way : 3.1) + 4 * Math.max(0, 0.44 - far(x, y));
                metal[i] = METAL[Mth.clamp((int) Math.round(t), 0, 6)];
            }
    }

    // --- painting ---

    /** @return whether it is still changing */
    boolean paint() {
        boolean goes = false;
        for (Pane p : panes) goes |= p != null && p.filled < 1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = glass.cell[i];
                if (kind[i] == NONE) continue;
                int skill = glass.skill(x, y);
                float look = skill < 0 ? 0 : near[skill];
                if (kind[i] != PANE) {
                    art[i] = 0xFF000000 | GlassPaint.mix(metal[i], 0xDDF4FF, look * 0.45);
                    light[i] = 0xFF000000;
                    continue;
                }
                Pane p = c >= 0 && c < Glass.MIDDLE ? panes[c] : null;
                boolean lit = p != null, front = false;
                if (lit && p.filled < 1) {
                    double d = Math.hypot(x + 0.5 - middle[c][0], y + 0.5 - middle[c][1]) / Math.hypot(box[c][2] - box[c][0], box[c][3] - box[c][1]) * 1.7;
                    lit = d < p.filled;
                    front = lit && d > p.filled - 0.16;
                }
                if (lit) lit(i, x, y, c, p, front, look);
                else empty(i, x, y, c, look);
            }
        return goes;
    }

    /** Which side of the pane this dot is at: 1 where its edge catches the light, -1 where it is in the shadow. */
    private int bevel(int x, int y) {
        boolean up = at(x - 1, y) != PANE || at(x, y - 1) != PANE, low = at(x + 1, y) != PANE || at(x, y + 1) != PANE;
        return up == low ? 0 : up ? -1 : 1;
    }

    private void empty(int i, int x, int y, int c, float look) {
        double d = far(x, y);
        boolean margin = c >= Glass.EDGE;
        int color = margin ? 0x1B3563 : 0x13284F;
        double shine = 1.7 - 1.5 * d;
        // long soft streaks, as in old glass
        double wave = Math.sin((x * 0.62 + y) * 0.24 + c * 1.9);
        shine += wave > 0.72 ? 0.36 : wave < -0.8 ? -0.16 : 0;
        int side = bevel(x, y);
        shine += side * 0.42;
        color = GlassPaint.shade(color, Math.max(0.5, shine));
        if (margin && (x + y) % 5 == 0 && (x - y + 400) % 5 == 0) color = 0x9CCBFF;
        color = GlassPaint.mix(color, 0x9FD4FF, look * 0.24);
        art[i] = (int) (255 * Mth.clamp((margin ? 0.8 : 0.62) + 0.12 * side + look * 0.1, 0, 1)) << 24 | color;
        light[i] = 0xFF000000 | GlassPaint.shade(0x1C3C78, margin ? 0.5 : 0.75);
    }

    private void lit(int i, int x, int y, int c, Pane p, boolean front, float look) {
        int own = p.color;
        double l;
        int[] b = box[c];
        if (p.picture == null) {
            // old glass: streaks of uneven width along the pane, lighter to the body where the light is
            double wave = Math.sin((x * 0.7 + y) * 0.33 + c * 1.3) + 0.6 * Math.sin((x * 0.6 + y) * 0.81 + c * 2.1);
            l = 0.56 + 0.1 * wave - 0.3 * far(x, y) + 0.12 * (1 - (y - b[1]) / (double) (b[3] - b[1]));
        } else {
            double k = Math.max((b[2] - b[0]) / (double) p.wide, (b[3] - b[1]) / (double) p.high);
            int px = Mth.clamp((int) ((x + 0.5 - (b[0] + b[2]) / 2.0) / k + p.wide / 2.0), 0, p.wide - 1),
                    py = Mth.clamp((int) ((y + 0.5 - (b[1] + b[3]) / 2.0) / k + p.high / 2.0), 0, p.high - 1);
            own = p.picture[py * p.wide + px];
            l = (own >> 16 & 255) * 0.3 / 255 + (own >> 8 & 255) * 0.59 / 255 + (own & 255) * 0.11 / 255;
            l = 0.3 + 0.62 * Math.pow(l, 0.7);
        }
        l = Math.floor((l + bevel(x, y) * 0.17) * 9 + 0.5) / 9;
        int color = GlassPaint.mix(GlassPaint.tone(p.color, l), own, p.picture == null ? 0 : 0.16);
        if (p.fresh < 1) color = GlassPaint.mix(color, 0x1A2744, (1 - p.fresh) * 0.8);
        if (front) color = GlassPaint.tone(p.color, 1);
        color = GlassPaint.mix(color, 0xFFFFFF, look * 0.1);
        art[i] = 0xF4000000 | color;
        light[i] = 0xFF000000 | GlassPaint.mix(GlassPaint.shade(p.color, p.fresh), color, 0.35);
    }

    void forget() {
        Arrays.fill(panes, null);
    }
}
