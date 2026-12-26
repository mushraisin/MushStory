package dev.mce.client.play;

import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.DuelPayloads;
import dev.mce.runtime.net.DuelPayloads.Side;
import dev.mce.runtime.net.DuelPayloads.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * What lies before a duel (D161): grass, a branch of a maple, and in the ground as many swords as blows each of the two
 * still bears. A blow is a streak of light that comes to the key; one that gets through cuts the picture. Pictures:
 * tools/make_duel.py.
 */
public final class DuelField {
    private static final int GRASS = 640, FAR = 64, NEAR = 48, SWORD_W = 44, SWORD_H = 118, BREAKS = 70, GUARD = 72, LEAF = 14;
    private static final int BRANCH_W = 330, BRANCH_H = 150;

    private static final class Spark {
        float x, y, wasX, wasY, vx, vy;
        int age, life;
    }

    private final Random random = new Random();
    private final List<Spark> sparks = new ArrayList<>();
    private final DuelCut cut = new DuelCut();
    /** The ticks since each of the swords broke, -1 while it stands: mine, theirs. */
    private int[][] broken = {{}, {}};

    /** The wind; it stands almost still while a blow comes. */
    private float wind, windWas, blows = 1;

    private DuelPayloads.State now;

    public void on(DuelPayloads.State s) {
        if (now == null || broken[0].length != s.mineOf() || broken[1].length != s.foesOf()) {
            broken = new int[][] {fresh(s.mineOf()), fresh(s.foesOf())};
            sparks.clear();
        }
        fall(broken[0], s.mine());
        fall(broken[1], s.foes());
        if (s.step() == Step.AFTER && s.right()) spark(s.side());
        now = s;
    }

    private static int[] fresh(int n) {
        int[] out = new int[n];
        java.util.Arrays.fill(out, -1);
        return out;
    }

    private static void fall(int[] swords, int left) {
        for (int i = Math.max(0, left); i < swords.length; i++) if (swords[i] < 0) swords[i] = 0;
    }

    public void reset() {
        now = null;
        broken = new int[][] {{}, {}};
        cut.close();
    }

    /** Where the key is, in dots of the picture. */
    private static int keyX(Side s, int w) {
        return w / 2 + (s == Side.LEFT ? -214 : s == Side.RIGHT ? 126 : 0); // on the left stands the player
    }

    private static int keyY(Side s, int h) {
        return s == Side.UP ? h / 2 - 88 : h / 2 - 14;
    }

    private void spark(Side side) {
        Stage t = Stage.now();
        for (int i = 0; i < 46; i++) {
            Spark p = new Spark();
            p.x = p.wasX = keyX(side, t.wide());
            p.y = p.wasY = keyY(side, t.high());
            double a = random.nextDouble() * Math.PI * 2;
            float v = 3 + random.nextFloat() * random.nextFloat() * 13;
            p.vx = (float) Math.cos(a) * v;
            p.vy = (float) Math.sin(a) * v * 0.7f - 1;
            p.life = 8 + random.nextInt(16);
            sparks.add(p);
        }
    }

    public void tick() {
        if (now == null) return;
        blows += ((now.step() == Step.BLOW ? 0.12f : now.step() == Step.AFTER ? 3.2f : 1) - blows) * 0.25f;
        windWas = wind;
        wind += blows;
        for (int[] row : broken) for (int i = 0; i < row.length; i++) if (row[i] >= 0) row[i]++;
        for (Spark p : sparks) {
            p.age++;
            p.wasX = p.x;
            p.wasY = p.y;
            p.x += p.vx;
            p.y += p.vy;
            p.vx *= 0.9f;
            p.vy = p.vy * 0.9f + 0.22f;
        }
        sparks.removeIf(p -> p.age >= p.life);
    }

    /**
     * @param in how far everything has come in
     * @param left of the time for the answer, 1 to 0
     * @param key what to press, null when nothing is asked
     * @param flash how much the last blow is still felt
     */
    public void draw(GuiGraphics g, Font font, String[] names, String words, float in, float left, String key, float flash, float partial) {
        if (now == null) return;
        Stage stage = Stage.now();
        int w = stage.wide(), h = stage.high(), down = Math.round((1 - in) * 90);
        float t = Mth.lerp(partial, windWas, wind);
        var pose = g.pose();
        pose.pushPose();
        pose.scale(stage.scale(), stage.scale(), 1);
        g.fillGradient(0, 0, w, 60, Ui.fade(0xC0060814, in), 0x00060814);
        branch(g, w, -14 - down, t);
        leaves(g, w, h, t, in);
        grass(g, "duel/grass_far", FAR, w, h - FAR + down, t, 3.2f);
        for (int side = 0; side < 2; side++) swords(g, side, w, h + down, t, partial);
        grass(g, "duel/grass_near", NEAR, w, h - NEAR + 6 + down, t * 1.2f + 40, -4.2f);
        g.fillGradient(0, h - 34, w, h, 0x00060509, Ui.fade(0xE0060509, in));
        if (key != null) {
            streak(g, now.side(), w, h, 1 - left);
            key(g, font, key, keyX(now.side(), w), keyY(now.side(), h), 1 - left, 1);
        } else if (flash > 0.05f && now.step() == Step.AFTER && now.right()) {
            int x = keyX(now.side(), w), y = keyY(now.side(), h);
            FarLook.glow(g, x, y, 60 + Math.round(90 * (1 - flash)), 0xFFFFE2B0, flash * 0.8f);
            key(g, font, "", x, y, 0, flash);
            star(g, x, y, flash);
        }
        for (Spark p : sparks) {
            float much = 1 - (p.age + partial) / p.life;
            float x = Mth.lerp(partial, p.wasX, p.x), y = Mth.lerp(partial, p.wasY, p.y);
            int s = much > 0.6f ? 2 : 1, tail = 1 + Math.round(3 * much);
            for (int i = 0; i < tail; i++) { // it draws a tail
                int px = Math.round(x - p.vx * i * 0.4f), py = Math.round(y - p.vy * i * 0.4f);
                float m = much * (1 - i / (tail + 1f));
                g.fill(px, py, px + s, py + s, Ui.fade(Ui.mix(0xFFFF5A1E, 0xFFFFF4D0, m), Math.min(1, m * 2)));
            }
        }
        if (in > 0.6f) {
            Ui.outlined(g, font, names[0], 14, h - 13, 0xFFC4D4F0, 0xFF07060E);
            Ui.outlined(g, font, names[1], w - 14 - font.width(names[1]), h - 13, 0xFFF0C4BC, 0xFF07060E);
            Ui.outlined(g, font, words, w / 2 - font.width(words) / 2, 14, 0xFFE8DCC8, 0xFF07060E);
        }
        pose.popPose();
        if (flash > 0.03f && !now.right() && (now.step() == Step.AFTER || now.step() == Step.LOST)) wound(g, stage, flash);
    }

    private void branch(GuiGraphics g, int w, int y, float t) {
        Quads q = new Quads(g, "duel/branch", BRANCH_W, BRANCH_H);
        int x = w - BRANCH_W + 58;
        for (int u = 0; u < BRANCH_W; u += 6) { // its end sways most
            float far = 1 - u / (float) BRANCH_W;
            q.add(x + u, y + Math.round(Mth.sin(t * 0.045f + far) * 4 * far * far), 6, BRANCH_H, u, 0);
        }
        q.end();
    }

    private void leaves(GuiGraphics g, int w, int h, float t, float in) {
        Quads q = new Quads(g, "duel/leaves", LEAF * 6, LEAF);
        for (int i = 0; i < 16; i++) {
            float own = Mth.frac(i * 0.618f), speed = 0.7f + own * 0.8f;
            float y = Mth.positiveModulo(i * 97 + t * speed, h + 60) - 30;
            float x = Mth.positiveModulo(i * 211 - t * (0.9f + own) + Mth.sin(t * 0.05f + i) * 18, w + 60) - 30;
            int turn = Mth.positiveModulo((int) (t * 0.14f + i * 1.7f), 6);
            q.add(Math.round(x), Math.round(y), LEAF, LEAF, turn * LEAF, 0, i % 3 == 0 ? 0x8A8090 : 0xFFFFFF, in);
        }
        q.end();
    }

    private void grass(GuiGraphics g, String picture, int high, int w, int y, float t, float sway) {
        Quads q = new Quads(g, picture, GRASS, high);
        for (int r = 0; r < high; r += 2) {
            float up = 1 - r / (float) high;
            int dx = Math.round(sway * up * up * (Mth.sin(t * 0.05f + r * 0.03f) + 0.5f * Mth.sin(t * 0.13f)));
            for (int x = -16; x < w + 16; x += GRASS) {
                int part = Math.min(GRASS, w + 16 - x);
                q.add(x + dx, y + r, part, 2, 0, r);
            }
        }
        q.end();
    }

    private void swords(GuiGraphics g, int side, int w, int h, float t, float partial) {
        int n = broken[side].length;
        if (n == 0) return;
        int step = Math.min(36, 230 / n), y = h - SWORD_H - 6;
        Quads q = new Quads(g, "duel/swords", SWORD_W * 6, SWORD_H * 2);
        // the one that breaks next is always the nearest to the middle
        for (int i = 0; i < n; i++) {
            int x = side == 0 ? 10 + i * step : w - 10 - SWORD_W - i * step, u = (side * 3 + i % 3) * SWORD_W, dy = i * 5 % 7;
            int gone = broken[side][i];
            if (gone < 0) {
                q.add(x, y + dy, SWORD_W, SWORD_H, u, 0);
                ribbon(q, x, y + dy, u, t + i * 9, 1);
                continue;
            }
            for (int c = 0; c < SWORD_W; c += 2) { // a jagged break
                int tooth = (c * 7 + i * 5) % 9;
                q.add(x + c, y + dy + BREAKS + tooth, 2, SWORD_H - BREAKS - tooth, u + c, BREAKS + tooth);
            }
            float age = gone + partial, away = side == 0 ? 1 : -1;
            if (age > 34) continue;
            float fx = x + away * age * 1.7f, fy = y + dy - age * 2.6f + age * age * 0.17f;
            for (int r = 0; r < BREAKS + 4; r += 2) { // it leans over as it falls
                int lean = Math.round(away * (BREAKS - r) * age * 0.012f);
                q.add(Math.round(fx) + lean, Math.round(fy) + r, SWORD_W, 2, u, r, 0xFFFFFF, (34 - age) / 8);
                q.add(Math.round(fx) + lean, Math.round(fy) + r, SWORD_W, 2, u, SWORD_H + r, 0xFFFFFF, (34 - age) / 8);
            }
        }
        q.end();
    }

    private static void ribbon(Quads q, int x, int y, int u, float t, float much) {
        for (int r = 20; r < 80; r += 2) {
            float low = Math.max(0, r - 34) / 40f;
            int dx = Math.round((Mth.sin(t * 0.11f - r * 0.12f) * 2.4f + Mth.sin(t * 0.05f) * 2) * low);
            q.add(x + dx, y + r, SWORD_W, 2, u, SWORD_H + r, 0xFFFFFF, much);
        }
    }

    /** The light on the edge that comes; when it is at the key, it is too late. */
    private static void streak(GuiGraphics g, Side side, int w, int h, float t) {
        int kx = keyX(side, w), ky = keyY(side, h);
        float x1 = kx, y1 = ky, x0 = side == Side.LEFT ? 0 : side == Side.RIGHT ? w : kx - 40,
                y0 = side == Side.UP ? 0 : ky - 74;
        float long_ = Mth.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)), head = (0.16f + 0.84f * t) * (1 - 30 / long_);
        int n = Math.max(2, Math.round(long_ * head));
        float tail = Math.max(0, head - 0.75f);
        int hx = Math.round(Mth.lerp(head, x0, x1)), hy = Math.round(Mth.lerp(head, y0, y1));
        FarLook.glow(g, hx, hy, 46, 0xFFFF6A3A, 0.55f);
        g.drawManaged(() -> {
            for (int pass = 0; pass < 2; pass++)
                for (int i = 0; i <= n; i++) {
                    float a = i / long_, k = (a - tail) / Math.max(0.001f, n / long_ - tail);
                    if (k < 0) continue;
                    int x = Math.round(Mth.lerp(a, x0, x1)), y = Math.round(Mth.lerp(a, y0, y1));
                    float r = pass == 0 ? 0.6f + 2.6f * k * k : 0.2f + 1.5f * k * k;
                    int half = Math.round(r), c = pass == 0 ? Ui.fade(0xFFFF5A2A, 0.25f + 0.5f * k) : Ui.fade(0xFFFFF2DA, 0.2f + 0.8f * k);
                    g.fill(x - half, y - half, x + half + 1, y + half + 1, c);
                }
        });
        FarLook.glow(g, hx, hy, 14, 0xFFFFF4E0, 0.9f);
    }

    private static void key(GuiGraphics g, Font font, String key, int x, int y, float hot, float much) {
        FarLook.glow(g, x, y, 58, hot > 0.7f ? 0xFFFF7A4A : 0xFFB8C8FF, (0.18f + 0.4f * hot) * much);
        Quads q = new Quads(g, "duel/guard", GUARD, GUARD);
        q.add(x - GUARD / 2f, y - GUARD / 2f, GUARD, GUARD, 0, 0, Ui.mix(0xFFFFFFFF, 0xFFFFB08A, hot * hot), much);
        q.end();
        if (key.isEmpty()) return;
        int big = font.width(key) * 2 <= 24 ? 2 : 1;
        key = Ui.fit(font, key, 26);
        g.pose().pushPose();
        g.pose().translate(x + 1 - (font.width(key) - 1) * big / 2, y - 7 * big / 2, 1);
        g.pose().scale(big, big, 1);
        g.drawString(font, key, 0, 0, Ui.mix(0xFFFFE2A8, 0xFFFFFFFF, hot), false);
        g.pose().popPose();
    }

    private static void run(GuiGraphics g, boolean steep, int i, float at, float half, int color) {
        int a = Math.round(at - half), b = Math.round(at + half);
        if (b <= a) return;
        if (steep) g.fill(a, i, b, i + 1, color);
        else g.fill(i, a, i + 1, b, color);
    }

    /** Two edges that met: four thin rays. */
    private static void star(GuiGraphics g, int x, int y, float flash) {
        int far = Math.round(20 + 70 * (1 - flash));
        g.drawManaged(() -> {
            for (int i = 0; i < far; i++) {
                float k = 1 - i / (float) far, half = 2.6f * k * k * flash + 0.3f;
                int c = Ui.fade(Ui.mix(0xFFFF9A4A, 0xFFFFF8E8, k), flash * Math.min(1, k * 2));
                for (int way = -1; way <= 1; way += 2) {
                    run(g, true, y + way * i / 2, x + way * i, half + 0.4f, c);
                    run(g, true, y + way * i / 2, x - way * i, half * 0.7f + 0.4f, c);
                }
            }
        });
    }

    private void wound(GuiGraphics g, Stage stage, float flash) {
        float turn = switch (now.side()) {
            case LEFT -> 24;
            case RIGHT -> 156;
            case UP -> 98;
        };
        float a = turn * Mth.DEG_TO_RAD, ux = Mth.cos(a), uy = Mth.sin(a), s = stage.scale();
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() * 0.48f, open = Math.min(1, flash * 1.25f);
        cut.draw(g, cx, cy, -uy, ux, 13 * open * s, 4 * open * s);
        // light in the gap, thin at its ends
        var pose = g.pose();
        pose.pushPose();
        pose.scale(s, s, 1);
        int mx = Math.round(cx / s), my = Math.round(cy / s);
        g.drawManaged(() -> {
            boolean steep = Math.abs(uy) > Math.abs(ux);
            float lean = steep ? ux / uy : uy / ux, across = 4 * open * Mth.sqrt(1 + lean * lean), half = (steep ? my : mx) + 20;
            for (int i = 0; i < (steep ? stage.high() : stage.wide()); i++) {
                float at = steep ? mx + (i - my) * lean : my + (i - mx) * lean;
                float thin = Math.max(0, 1 - Math.abs(i - (steep ? my : mx)) / half);
                run(g, steep, i, at, across * (0.35f + 0.65f * thin), Ui.fade(0xFF8A1420, open));
                run(g, steep, i, at, across * 0.72f * thin, Ui.fade(0xFFFF4A30, open));
                run(g, steep, i, at, across * 0.42f * thin * thin, Ui.fade(0xFFFFF0DC, open));
            }
        });
        g.fill(0, 0, stage.wide(), stage.high(), Ui.fade(0xFF7A0A14, flash * 0.22f));
        pose.popPose();
    }
}
