package dev.mce.client.play;

import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * The stages of a large event as lanterns on a rod (D277): those that are over burn, the one that goes on fills with light.
 * The picture is painted by {@code tools/make_happening.py}.
 */
final class HappeningBar {
    private static final int WIDE = 128, TALL = 64, PITCH = 24, LAMP = 16, LAMP_HIGH = 26, MOST = 9;
    private static final int LEAST = 110, ROOM = 200, TUBE = 7;

    private static final class Spark {
        float x, y, wasX, wasY, vx, vy;
        int age, life;
    }

    /** What is written on the board. */
    record Words(String title, String text, String count, String time) {}

    private final List<Spark> sparks = new ArrayList<>();
    private final Random random = new Random();
    private float[] light = {}, lightWas = {}, sway = {};
    private float tube, tubeWas, named, namedWas, beat;
    private int age;

    /** @param stages how many there are */
    void begin(int stages) {
        light = new float[stages];
        lightWas = new float[stages];
        sway = new float[stages];
        tube = tubeWas = named = namedWas = beat = 0;
        sparks.clear();
    }

    /** Somebody has brought it forward. */
    void beat() {
        beat = 1;
    }

    /** The lantern of this stage is full. */
    void over(int stage) {
        if (stage < 0 || stage >= light.length) return;
        sway[stage] = 1;
        for (int i = 0; i < 12; i++) {
            Spark s = new Spark();
            s.x = s.wasX = left(stage) + LAMP / 2f + (random.nextFloat() - 0.5f) * 8;
            s.y = s.wasY = 22 + random.nextFloat() * 6;
            s.vx = (random.nextFloat() - 0.5f) * 1.6f;
            s.vy = -0.4f - random.nextFloat() * 1.1f;
            s.life = 16 + random.nextInt(14);
            sparks.add(s);
        }
    }

    /** @param stage the one that goes on, {@code part} how far it is; {@code title} whether the name is shown */
    void tick(int stage, float part, boolean title) {
        age++;
        beat *= 0.8f;
        tubeWas = tube;
        tube += (part - tube) * 0.25f;
        namedWas = named;
        named = Mth.clamp(named + (title ? 0.12f : -0.08f), 0, 1);
        for (int i = 0; i < light.length; i++) {
            lightWas[i] = light[i];
            light[i] += ((i < stage ? 1 : i == stage ? part : 0) - light[i]) * 0.2f;
            sway[i] *= 0.95f;
        }
        for (Spark s : sparks) {
            s.age++;
            s.wasX = s.x;
            s.wasY = s.y;
            s.x += s.vx;
            s.y += s.vy;
            s.vy += 0.03f;
        }
        sparks.removeIf(s -> s.age >= s.life);
    }

    private int first = 0;

    private int shown() {
        return Math.min(MOST, light.length);
    }

    /** So much of the top of the screen it takes. */
    int low;

    private float left(int i) {
        return (i - first) * PITCH - shown() * PITCH / 2f + (PITCH - LAMP) / 2f;
    }

    void draw(GuiGraphics g, Font font, Words w, int stage, boolean goal, float in, int top, float partial) {
        Stage view = Stage.now();
        float t = age + partial;
        first = Mth.clamp(stage - MOST / 2, 0, Math.max(0, light.length - MOST));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, top, 0);
        pose.scale(view.scale(), view.scale(), 1);
        pose.translate(Math.round(view.wide() / 2), Math.round((in - 1) * (top > 0 ? 8 : 48)) + 9, 0);
        boolean lamps = light.length > 1;
        int under = lamps ? 36 : 2;

        List<String> lines = new ArrayList<>();
        for (var part : font.getSplitter().splitLines(w.text, ROOM - 20, net.minecraft.network.chat.Style.EMPTY)) lines.add(part.getString().strip());
        while (lines.size() > 2) lines.removeLast();
        float name = w.title.isEmpty() ? 0 : Ui.settle(Mth.lerp(partial, namedWas, named));
        boolean time = !w.time.isEmpty(), row = goal || time;
        int wide = LEAST;
        for (String s : lines) wide = Math.max(wide, Ui.ink(font, s) + 22);
        if (name > 0.01f) wide = Math.max(wide, Math.round(Math.min(ROOM, Ui.ink(font, w.title) + 30) * name));
        wide = Math.min(ROOM, wide + (wide & 1));
        int high = 9 + Math.round(11 * name) + lines.size() * 10 + (row ? 11 : 0);

        low = Math.round(top + (under + high + 9) * in * view.scale());
        Quads out = new Quads(g, "happening/lanterns", WIDE, TALL);
        out.alpha = Math.min(1, in * 1.4f);
        int x = -wide / 2, tubeLeft = x + 8 + (time ? Ui.ink(font, w.time) + 5 : 0), tubeRight = -x - 8 - (goal ? Ui.ink(font, w.count) + 5 : 0);
        int line = under + high - 14;
        if (lamps) rod(out, t, partial, stage);
        if (high > 9 + 4) board(out, x, under, wide, high); // a stage without words has only its lantern
        if (row) tube(out, tubeLeft, line + 1, tubeRight - tubeLeft, Mth.lerp(partial, tubeWas, tube));
        for (Spark s : sparks) out.add(Mth.lerp(partial, s.wasX, s.x) - 2, Mth.lerp(partial, s.wasY, s.y) - 2, 5, 5, 41, 0, 0xFFFFFF, (1 - (s.age + partial) / s.life) * 1.6f);
        out.end();

        float a = out.alpha;
        int y = under + 5;
        if (name > 0.01f) {
            float seen = a * Math.max(0, name * 4 - 3); // gone before the words come up to its place
            if (seen > 0.05f) text(g, font, Ui.fit(font, w.title, ROOM - 24), 0, y, Ui.fade(0xFFFFD98A, seen), seen);
            y += Math.round(11 * name);
        }
        for (String s : lines) {
            text(g, font, s, 0, y, Ui.fade(0xFFE8EEFF, a), a);
            y += 10;
        }
        int pale = Ui.fade(Ui.mix(0xFFB8C6E6, 0xFFFFE9B0, Mth.clamp(beat, 0, 1)), a);
        if (time) left(g, font, w.time, x + 8, line, pale, a);
        if (goal) left(g, font, w.count, -x - 8 - Ui.ink(font, w.count), line, pale, a);
        pose.popPose();
    }

    private void rod(Quads out, float t, float partial, int stage) {
        int n = shown(), half = n * PITCH / 2 + 2;
        for (int x = -half; x < half; x += 16) out.add(x, 4, Math.min(16, half - x), 6, 0, 29);
        out.add(-half - 8, 2, 10, 8, 16, 28);
        out.add(half - 2, 2, 10, 8, 26, 28);
        for (int i = first; i < first + n; i++) {
            float lit = Mth.lerp(partial, lightWas[i], light[i]), x = left(i);
            boolean now = i == stage;
            // each row of dots hangs a little further out the lower it is
            float swing = (Mth.sin(t * 0.07f + i * 1.7f) * 0.6f + Mth.sin(t * 0.35f) * sway[i] * 4 + (now ? Mth.sin(t * 0.5f) * beat * 2 : 0));
            int skin = lit > 0.97f || now ? 16 : 0;
            for (int r = 0; r < LAMP_HIGH; r++) out.add(x + Math.round(swing * r / LAMP_HIGH), 7 + r, LAMP, 1, skin, r);
            int full = lit > 0.97f ? 11 : Math.round(lit * 11), flick = Mth.sin(t * 0.3f + i * 2.3f) > 0.4f ? 1 : 0;
            for (int r = 11 - full; r < 11; r++)
                out.add(x + 4 + Math.round(swing * (r + 11) / LAMP_HIGH), 18 + r, 8, 1, 32, r, 0xFFFFFF, 0.86f + 0.14f * flick);
        }
        float beatWing = Mth.sin(t * 0.12f) * 0.5f + beat;
        int fold = Math.round(Mth.clamp(beatWing, -1, 1));
        out.add(-15 + fold, -6, 13, 14, 38, 28);
        out.add(2 - fold, -6, 13, 14, 55, 28);
        out.add(-2, -6, 4, 14, 51, 28);
    }

    private static void board(Quads out, int x, int y, int w, int h) {
        out.add(x, y, 6, 4, 72, 0);
        out.add(x + w - 6, y, 6, 4, 90, 0);
        out.add(x, y + h - 4, 6, 4, 72, 16);
        out.add(x + w - 6, y + h - 4, 6, 4, 90, 16);
        out.stretched(x + 6, y, w - 12, 4, 80, 0, 4, 4);
        out.stretched(x + 6, y + h - 4, w - 12, 4, 80, 16, 4, 4);
        int half = (h - 8) / 2;
        out.stretched(x, y + 4, w, half, 72, 5, 24, 1);
        // the sides are drawn with their own dots: the middle alone is stretched
        out.stretched(x, y + 4, 6, half, 72, 5, 6, 1);
        out.stretched(x + 6, y + 4, w - 12, half, 80, 5, 4, 1);
        out.stretched(x + w - 6, y + 4, 6, half, 90, 5, 6, 1);
        out.stretched(x, y + 4 + half, 6, h - 8 - half, 72, 12, 6, 1);
        out.stretched(x + 6, y + 4 + half, w - 12, h - 8 - half, 80, 12, 4, 1);
        out.stretched(x + w - 6, y + 4 + half, 6, h - 8 - half, 90, 12, 6, 1);
    }

    private static void tube(Quads out, int x, int y, int w, float part) {
        out.add(x, y, 4, TUBE, 72, 24);
        out.stretched(x + 4, y, w - 8, TUBE, 77, 24, 2, TUBE);
        out.add(x + w - 4, y, 4, TUBE, 80, 24);
        int full = Math.round((w - 4) * Mth.clamp(part, 0, 1));
        if (full > 0) out.stretched(x + 2, y + 2, full, 3, 88, 24, 2, 3);
        if (full > 1) out.add(x + 1 + full, y + 2, 1, 3, 91, 24);
    }

    private static void text(GuiGraphics g, Font font, String s, int middle, int y, int color, float a) {
        left(g, font, s, middle - Ui.ink(font, s) / 2, y, color, a);
    }

    private static void left(GuiGraphics g, Font font, String s, int x, int y, int color, float a) {
        g.drawString(font, s, x + 1, y + 1, Ui.fade(0xFF05070F, a), false);
        g.drawString(font, s, x, y, color, false);
    }
}
