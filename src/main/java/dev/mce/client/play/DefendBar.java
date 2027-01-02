package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * What is guarded, as a fence that is broken stake by stake from both ends (D270). The picture is painted by
 * {@code tools/make_defend.py}.
 */
final class DefendBar {
    private static final int WIDE = 224, TALL = 176, HIGH = 40, PITCH = 16, N = 14;
    /** Where the earth, the board and the skull are in the picture. */
    private static final int EARTH = 120, BOARD = 132, BOARD_HIGH = 27, SKULL = 162;

    private static final int WHOLE = 0, CRACKED = 1, STUMP = 2;

    private static final class Splinter {
        float x, y, wasX, wasY, vx, vy;
        int u, v, w, h, age, life;
    }

    private final List<Splinter> flying = new ArrayList<>();
    private final Random random = new Random();
    /** How each pair of stakes stands, from the ends to the middle. */
    private final int[] stands = new int[N / 2];
    private float hit;
    private int age;

    int age() {
        return age;
    }

    /** From the part that is left to one of the pairs; the last one holds as long as anything does. */
    private static int state(int pair, float part) {
        int lost = part <= 0 ? N : Math.min(N - 1, (int) Math.ceil((1 - part) * N - 0.001));
        return Mth.clamp(lost - pair * 2, WHOLE, STUMP);
    }

    void begin(float part) {
        flying.clear();
        hit = 0;
        for (int i = 0; i < stands.length; i++) stands[i] = state(i, part);
    }

    void hit(float was, float now) {
        hit = 1;
        for (int i = 0; i < stands.length; i++) {
            int to = state(i, now);
            if (to == stands[i]) continue;
            stands[i] = to;
            for (int at : new int[] {i, N - 1 - i}) splinters(at, to == STUMP ? 16 : 6);
            MceSounds.play(to == STUMP ? SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR : SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1.1f, 0.25f);
        }
    }

    private void splinters(int stake, int n) {
        for (int i = 0; i < n; i++) {
            Splinter s = new Splinter();
            s.w = 2 + random.nextInt(3);
            s.h = 3 + random.nextInt(6);
            s.u = stake * PITCH + 2 + random.nextInt(10);
            s.v = 6 + random.nextInt(24);
            s.x = s.wasX = s.u;
            s.y = s.wasY = s.v;
            s.vx = (random.nextFloat() - 0.5f) * 3;
            s.vy = -1 - random.nextFloat() * 1.8f;
            s.life = 18 + random.nextInt(14);
            flying.add(s);
        }
    }

    void tick(float part) {
        age++;
        hit *= 0.8f;
        for (Splinter s : flying) {
            s.age++;
            s.wasX = s.x;
            s.wasY = s.y;
            s.x += s.vx;
            s.y += s.vy;
            s.vy += 0.3f;
        }
        flying.removeIf(s -> s.age >= s.life);
    }

    /** @param top so much above it is taken by something else */
    void draw(GuiGraphics g, Font font, String title, String words, int foes, boolean fence, float part, float in, int top, float partial) {
        Stage stage = Stage.now();
        float shake = Mth.sin((age + partial) * 2.4f) * hit * 2;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, top, 0);
        pose.scale(stage.scale(), stage.scale(), 1);
        pose.translate(stage.wide() / 2 - WIDE / 2, Math.round((in - 1) * 30), 0);
        Quads out = new Quads(g, "defend/fence", WIDE, TALL);
        out.alpha = Math.min(1, in * 1.5f);
        int y = fence ? 2 : -34;
        if (fence) {
            for (int i = 0; i < N; i++) {
                int pair = Math.min(i, N - 1 - i), how = stands[pair];
                boolean next = pair == 0 || stands[pair - 1] == STUMP; // the one that is being beaten
                int dx = next ? Math.round(shake) : 0;
                out.add(i * PITCH + dx, y, PITCH, HIGH, i * PITCH, how * HIGH);
                // little is left: the wood glows from the fire behind it
                if (part < 0.3f && how != STUMP) out.add(i * PITCH + dx, y, PITCH, HIGH, i * PITCH, how * HIGH, 0xFF5A40, 0.25f + 0.2f * Mth.sin((age + partial) * 0.25f));
            }
            out.add(0, y + 31, WIDE, 10, 0, EARTH);
            for (Splinter s : flying)
                out.add(Math.round(Mth.lerp(partial, s.wasX, s.x)), y + Math.round(Mth.lerp(partial, s.wasY, s.y)), s.w, s.h, s.u, s.v, 0xFFFFFF, (1 - (s.age + partial) / s.life) * 2);
        }
        int board = y + 41;
        boolean named = !title.isEmpty();
        if (named) out.add(0, board, WIDE, BOARD_HIGH, 0, BOARD);
        else out.add(0, board, WIDE, 13, 0, BOARD + 14);
        int line = named ? board + 17 : board + 3, count = foes > 0 ? 16 + font.width("" + foes) : 0;
        int x = (WIDE - Ui.ink(font, words) - count) / 2;
        if (foes > 0) out.add(x + Ui.ink(font, words) + 5, line - 1, 9, 9, 0, SKULL);
        out.end();
        int light = Ui.fade(0xFFF4E3C0, out.alpha), dark = Ui.fade(0xFF1A0E0A, out.alpha);
        if (named) text(g, font, Ui.fit(font, title, 150), (WIDE - Ui.ink(font, Ui.fit(font, title, 150))) / 2, board + 3, Ui.fade(0xFFFFD98A, out.alpha), dark);
        text(g, font, words, x, line, light, dark);
        if (foes > 0) text(g, font, "" + foes, x + Ui.ink(font, words) + 16, line, light, dark);
        pose.popPose();
    }

    private static void text(GuiGraphics g, Font font, String s, int x, int y, int color, int dark) {
        g.drawString(font, s, x + 1, y + 1, dark, false);
        g.drawString(font, s, x, y, color, false);
    }

    /** One of them is not seen: on an ellipse near the edge, towards where they are. */
    void skull(GuiGraphics g, Projection.Spot s, float much) {
        // whoever is behind is shown below
        float a = (float) Math.atan2(s.behind() ? g.guiHeight() : s.y(), s.behind() ? -s.x() : s.x()), dot = Stage.now().scale();
        float x = g.guiWidth() / 2f + Mth.cos(a) * g.guiWidth() * 0.44f, y = g.guiHeight() / 2f + Mth.sin(a) * g.guiHeight() * 0.36f;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(Projection.snap(x), Projection.snap(y), 0);
        pose.scale(dot, dot, 1);
        Quads out = new Quads(g, "defend/fence", WIDE, TALL);
        out.alpha = Math.min(1, much);
        out.add(-4, -4, 9, 9, 0, SKULL);
        out.end();
        pose.popPose();
    }
}
