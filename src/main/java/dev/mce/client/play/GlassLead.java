package dev.mce.client.play;

import java.util.ArrayList;
import java.util.List;

/** The metal between pieces of glass, with volume and light from the upper left, and rivets where lines meet (D129). */
final class GlassLead {
    private static final int[] STEEL = {0x090D18, 0x141C30, 0x22304E, 0x34486F, 0x52709E, 0x86A6D0, 0xD2E4FA},
            LEAD = {0x0B0C14, 0x181B28, 0x292E40, 0x3F465C, 0x5E687F, 0x8C97AC, 0xCFD6E2},
            GOLD = {0x2E1612, 0x5C3016, 0x94581E, 0xCA8A2C, 0xF0C050, 0xFFE690, 0xFFFCDE};
    private static final int REACH = 6;

    /** The metal at each dot, 0 where there is none. */
    final int[] metal;
    /** How deep in the shadow of the metal a piece of glass is, below 0: how bright its edge is. */
    final float[] shade;

    GlassLead(Glass glass, double size) {
        int w = glass.w, h = glass.h;
        metal = new int[w * h];
        shade = new float[w * h];
        int[] tones = glass.look.equals("jug") ? GOLD : glass.look.equals("wing") ? STEEL : LEAD;
        double wide = glass.look.equals("jug") ? 1.7 : size < 0.6 ? 1.6 : 2.3;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (glass.cell[y * w + x] == Glass.OUT) continue;
                double best = 1e9, bx = 0, by = 0;
                for (int dy = -REACH; dy <= REACH; dy++)
                    for (int dx = -REACH; dx <= REACH; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h || !glass.lead[ny * w + nx]) continue;
                        double d = Math.hypot(dx, dy);
                        if (d >= best) continue;
                        best = d;
                        bx = dx;
                        by = dy;
                    }
                if (best > REACH) continue;
                // above and left of the line its side looks to the light
                double to = best == 0 ? 0 : (bx * 0.56 + by * 0.83) / best;
                if (best <= wide) {
                    double k = best / wide, tone = 3.9 + to * k * 2.6 - (best > wide - 0.9 ? 1.1 : 0);
                    metal[y * w + x] = 0xFF000000 | tones[(int) Math.clamp(Math.round(tone), 0, 6)];
                } else if (best < wide + 3) shade[y * w + x] = (float) (-to * (1 - (best - wide) / 3));
            }
        for (int[] at : joints(glass, size)) rivet(w, h, at[0], at[1], size < 0.6 ? 2 : 3.4);
    }

    /** Where three lines meet, not too near to each other. */
    private static List<int[]> joints(Glass glass, double size) {
        List<int[]> out = new ArrayList<>();
        double apart = 13 * size;
        for (int y = 1; y < glass.h - 1; y++)
            for (int x = 1; x < glass.w - 1; x++) {
                int a = glass.here(x, y),
                        b = glass.here(x + 1, y),
                        c = glass.here(x, y + 1),
                        d = glass.here(x + 1, y + 1);
                int many = 1 + (b != a ? 1 : 0) + (c != a && c != b ? 1 : 0) + (d != a && d != b && d != c ? 1 : 0);
                if (many < 3) continue;
                int px = x, py = y;
                if (out.stream().noneMatch(o -> Math.hypot(o[0] - px, o[1] - py) < apart)) out.add(new int[] {x, y});
            }
        return out;
    }

    private void rivet(int w, int h, int cx, int cy, double r) {
        for (int y = (int) (cy - r); y <= cy + r + 1; y++)
            for (int x = (int) (cx - r); x <= cx + r + 1; x++) {
                double dx = x - cx - 0.5, dy = y - cy - 0.5, d = Math.hypot(dx, dy);
                if (x < 0 || y < 0 || x >= w || y >= h || d > r) continue;
                double tone = 3.7 - (dx * 0.56 + dy * 0.83) / r * 3;
                metal[y * w + x] = 0xFF000000 | GOLD[d > r - 0.8 ? 0 : (int) Math.clamp(Math.round(tone), 1, 6)];
            }
    }
}
