package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Wounds.Cure;
import dev.mce.data.model.Wounds.Way;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** What the hand does with a medicine on a part of the body (D98): each way has its own movement and its own guide. */
final class CareHand {
    private static final int STITCHES = 6;
    /** The way round a limb is seen from the side a little. */
    private static final float FLAT = 0.42f;

    private final Cure cure;
    private float x, y, r;
    private double wasX, wasY, lastAngle, moved;
    private boolean begun;
    private float done, was;
    /** How far a hand can be by now, however quick it is. */
    private float may;

    private int age, stitch;

    /** Seconds this hand needs: a skill makes it quicker. */
    private final double seconds;

    CareHand(Cure cure, double quick) {
        this.cure = cure;
        seconds = cure.seconds() / quick;
    }

    Way way() {
        return cure.way();
    }

    /** @param box the part on the screen; it moves as the camera does */
    void place(float[] box) {
        x = (box[0] + box[2]) / 2;
        y = (box[1] + box[3]) / 2;
        r = Mth.clamp((box[2] - box[0]) * 0.5f + 16, 26, 74);
        if (way() != Way.STITCH) return;
        // the thread goes over the cut, which is in the upper part; on the head beside the eyes
        boolean head = box[3] - box[1] < (box[2] - box[0]) * 1.2f;
        x += head ? (box[2] - box[0]) * 0.22f : 0;
        y = box[1] + (box[3] - box[1]) * (head ? 0.17f : 0.42f);
        r = Mth.clamp((box[2] - box[0]) * 0.42f, 24, 40);
    }

    float done(float partial) {
        return Mth.lerp(partial, was, done);
    }

    boolean over() {
        return done >= 1;
    }

    /** So much may be done in one tick at most: a quick hand needs six tenths of the time. */
    private float most() {
        return (float) (1 / (seconds * 12));
    }

    private double angle(double mx, double my) {
        return Math.atan2((my - y) / FLAT, mx - x);
    }

    /** The first click on the wound, or the next stitch. */
    void press(double mx, double my) {
        wasX = mx;
        wasY = my;
        lastAngle = angle(mx, my);
        begun = true;
        if (way() != Way.STITCH || over()) return;
        float[] p = point(stitch);
        if (Math.hypot(mx - p[0], my - p[1]) > 12) return;
        stitch++;
        done = stitch / (float) STITCHES;
        MceSounds.play(SoundEvents.LEASH_KNOT_PLACE, 1.3f + stitch * 0.06f, 0.6f);
    }

    /** @param held the button is down */
    void tick(double mx, double my, boolean held) {
        age++;
        was = done;
        if (way() == Way.STITCH || over()) return;
        if (!held) {
            begun = false;
            done = may = Math.max(0, done - 0.02f);
            return;
        }
        if (!begun) press(mx, my);
        double step = switch (way()) {
            case WIND, TURN -> {
                double a = angle(mx, my), by = Math.abs(Mth.wrapDegrees(Math.toDegrees(a - lastAngle)));
                lastAngle = a;
                yield Math.hypot(mx - x, (my - y) / FLAT) < 6 ? 0 : by / 360 / (way() == Way.WIND ? 3 : 2);
            }
            case RUB -> {
                double by = Math.hypot(mx - wasX, my - wasY);
                yield Math.abs(mx - x) > r * 1.5 || Math.abs(my - y) > r * 1.5 ? 0 : by / (r * 12);
            }
            default -> 1 / (seconds * 20);
        };
        wasX = mx;
        wasY = my;
        may = Math.min(1, Math.max(may, done) + most());
        done = Math.min(may, done + (float) step);
        moved += step;
        if (moved > 0.12) {
            moved = 0;
            sound();
        }
    }

    private void sound() {
        switch (way()) {
            case WIND, HOLD -> MceSounds.play(SoundEvents.WOOL_STEP, 1.1f + done * 0.3f, 0.7f);
            case TURN -> MceSounds.play(SoundEvents.LEASH_KNOT_PLACE, 0.8f + done * 0.3f, 0.6f);
            case RUB ->
                MceSounds.play(cure.clean() ? SoundEvents.BOTTLE_EMPTY : SoundEvents.SLIME_BLOCK_STEP, 1.2f, 0.35f);
            case DRINK -> MceSounds.play(SoundEvents.GENERIC_DRINK, 1, 0.5f);
            default -> {}
        }
    }

    // --- the guide ---

    void draw(GuiGraphics g, float partial, float a) {
        float p = done(partial), t = age + partial;
        switch (way()) {
            case WIND, TURN -> round(g, p, t, a);
            case RUB -> across(g, p, t, a);
            case STITCH -> points(g, t, a);
            default -> Dots.ring(g, x, y, r, 2, 0, 1, Ui.fade(Game.muted(), 0.5f * a));
        }
        if (way() == Way.HOLD || way() == Way.DRINK) Dots.ring(g, x, y, r, 2, 0, p, Ui.fade(Game.shine(), a));
    }

    private static void dot(GuiGraphics g, float x, float y, int size, int c) {
        int x0 = Math.round(x - size / 2f), y0 = Math.round(y - size / 2f);
        g.fill(x0 - 1, y0 - 1, x0 + size + 1, y0 + size + 1, Ui.fade(0xFF050A16, (c >>> 24) / 400f));
        g.fill(x0, y0, x0 + size, y0 + size, c);
    }

    /** Dots around the limb; those behind it are faint, a light one runs ahead of the hand. */
    private void round(GuiGraphics g, float p, float t, float a) {
        int n = 24;
        double turns = way() == Way.WIND ? 3 : 2, part = p * turns % 1;
        for (int i = 0; i < n; i++) {
            double k = i / (double) n, w = k * Math.PI * 2 + (begun ? lastAngle - part * Math.PI * 2 : -Math.PI / 2);
            boolean lit = k < part;
            float deep = Math.sin(w) < 0 ? 0.4f : 1;
            dot(
                    g,
                    x + r * (float) Math.cos(w),
                    y + r * FLAT * (float) Math.sin(w),
                    lit ? 4 : 3,
                    Ui.fade(lit ? Game.shine() : Game.calm(), a * deep * (lit ? 1 : 0.8f)));
        }
        double lead = begun ? lastAngle + 0.45 : t * 0.11;
        for (int i = 0; i < 4; i++) {
            double w = lead - i * 0.16;
            dot(
                    g,
                    x + r * (float) Math.cos(w),
                    y + r * FLAT * (float) Math.sin(w),
                    5 - i,
                    Ui.fade(0xFFFFFFFF, a * (0.95f - i * 0.22f)));
        }
    }

    private void across(GuiGraphics g, float p, float t, float a) {
        float k = Mth.sin(t * 0.16f);
        for (int i = -5; i <= 5; i++) {
            boolean lit = (i + 5) / 10f < p;
            dot(
                    g,
                    x + i * r / 5.5f,
                    y + r * 0.72f,
                    lit ? 3 : 2,
                    Ui.fade(lit ? Game.shine() : Game.calm(), a * (lit ? 1 : 0.6f)));
        }
        if (!begun) dot(g, x + k * r * 0.9f, y + r * 0.72f, 5, Ui.fade(0xFFFFFFFF, 0.9f * a));
    }

    /** Above and below the cut in turn. */
    private float[] point(int i) {
        return new float[] {x + (i - (STITCHES - 1) / 2f) * r * 0.36f, y + (i % 2 == 0 ? -1 : 1) * r * 0.24f};
    }

    private void points(GuiGraphics g, float t, float a) {
        for (int i = 0; i + 1 < stitch; i++) {
            float[] from = point(i), to = point(i + 1);
            for (int k = 1; k < 8; k++)
                dot(g, Mth.lerp(k / 8f, from[0], to[0]), Mth.lerp(k / 8f, from[1], to[1]), 1, Ui.fade(0xFFF2E9DA, a));
        }
        for (int i = 0; i < STITCHES; i++) {
            float[] p = point(i);
            boolean next = i == stitch;
            int c = i < stitch ? Game.shine() : next ? 0xFFFFFFFF : Game.calm();
            dot(g, p[0], p[1], next ? 5 : 3, Ui.fade(c, a * (i <= stitch ? 1 : 0.55f)));
            if (next) Dots.ring(g, p[0], p[1], 7 + Mth.sin(t * 0.2f) * 1.5f, 1, 0, 1, Ui.fade(0xFFFFFFFF, 0.6f * a));
        }
    }
}
