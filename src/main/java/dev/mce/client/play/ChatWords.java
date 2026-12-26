package dev.mce.client.play;

import dev.mce.client.look.Tint;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Chat.Trace;
import dev.mce.runtime.anim.Speech;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * A line that is heard from afar (D122). A word that is not understood is only dust of light, a trace of sound or a
 * wave; nearer to who speaks it gathers into letters. What was understood once stays.
 */
final class ChatWords {
    private static final int ROOM = 190, ROW = 11, MOTES = 7, SOFT = 14;
    /** A word is almost there when so little is missing. */
    private static final float ALMOST = 0.22f;

    private static final class Word {
        String text;
        int x, row;
        float said, needs, shown;
    }

    private final Font font;
    private final Trace look;
    private final List<Word> words = new ArrayList<>();
    private final int[] wide;
    final int rows;
    private final long seed;

    ChatWords(Font font, String text, int ticks, Trace look) {
        this.font = font;
        this.look = look;
        seed = text.hashCode();
        double pace = Speech.pace(text, ticks);
        List<Integer> ends = new ArrayList<>();
        int x = 0, row = 0, at = 0;
        for (String s : text.split(" ")) {
            if (s.isEmpty()) continue;
            Word w = new Word();
            w.text = s;
            int width = font.width(s);
            if (x > 0 && x + width > ROOM) {
                ends.add(x - font.width(" "));
                x = 0;
                row++;
            }
            w.x = x;
            w.row = row;
            w.said = (float) (at / pace);
            x += width + font.width(" ");
            at += s.length() + 1;
            words.add(w);
        }
        ends.add(Math.max(0, x - font.width(" ")));
        wide = ends.stream().mapToInt(i -> i).toArray();
        rows = wide.length;
        // spread evenly, so half as near is half of the words
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) order.add(i);
        Collections.shuffle(order, new Random(seed));
        for (int i = 0; i < words.size(); i++) words.get(i).needs = (order.get(i) + 0.5f) / words.size() * 0.92f;
    }

    int width() {
        int most = 0;
        for (int w : wide) most = Math.max(most, w);
        return most;
    }

    int height() {
        return rows * ROW;
    }

    /** @param hears 0..1, how much is understood from here */
    void tick(float age, float hears) {
        for (Word w : words) {
            if (age < w.said) continue;
            float to = hears >= w.needs ? 1 : Mth.clamp(1 - (w.needs - hears) / ALMOST, 0, 1) * 0.55f;
            if (to > w.shown || w.shown < 0.98f) w.shown = Mth.approach(w.shown, to, to > w.shown ? 0.09f : 0.04f);
        }
    }

    /** @param cx the middle of the words, @param y their upper edge */
    void render(GuiGraphics g, float cx, float y, float age, float alpha) {
        if (alpha < 0.03f) return;
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        for (int row = 0; row < rows; row++) shade(g, row, age, alpha);
        for (Word w : words) {
            float in = Mth.clamp((age - w.said) / 5, 0, 1) * alpha;
            if (in > 0.02f) word(g, w, w.x - wide[w.row] / 2, w.row * ROW, age, in);
        }
        g.pose().popPose();
    }

    /** Dark behind the words, soft at its ends; it grows while they are said. */
    private void shade(GuiGraphics g, int row, float age, float alpha) {
        float end = 0;
        for (Word w : words) if (w.row == row) end += font.width(w.text + " ") * Mth.clamp((age - w.said) / 5, 0, 1);
        if (end < 1) return;
        int x0 = -wide[row] / 2 - 4, x1 = x0 + Math.round(end) + 4, y0 = row * ROW - 2, y1 = y0 + ROW;
        int dark = Ui.fade(Tint.PHONE_WORDS_EDGE.now(), 0.56f * alpha);
        g.fill(x0, y0, x1, y1, dark);
        for (int i = 0; i < SOFT; i++) {
            int c = Ui.fade(Tint.PHONE_WORDS_EDGE.now(), 0.56f * alpha * (1 - (i + 1f) / (SOFT + 1)));
            g.fill(x0 - i - 1, y0, x0 - i, y1, c);
            g.fill(x1 + i, y0, x1 + i + 1, y1, c);
        }
        int edge = Ui.fade(Tint.PHONE_WORDS_EDGE.now(), 0.26f * alpha);
        if (row == 0) g.fill(x0, y0 - 1, x1, y0, edge);
        if (row == rows - 1) g.fill(x0, y1, x1, y1 + 1, edge);
    }

    private void word(GuiGraphics g, Word w, int x, int y, float age, float in) {
        float letters = Mth.clamp((w.shown - 0.6f) / 0.4f, 0, 1);
        if (letters > 0.03f) g.drawString(font, w.text, x, y, Ui.text(Game.text(), in * letters), true);
        float rest = in * (1 - letters);
        if (rest < 0.03f) return;
        // gold for a moment, while it becomes a word
        float gold = Mth.clamp((w.shown - 0.3f) / 0.3f, 0, 1);
        int color = Ui.mix(Ui.mix(Game.blue(), Game.text(), 0.35f), Game.gold(), gold);
        switch (look) {
            case DUST -> dust(g, w, x, y, age, rest, color);
            case BARS -> bars(g, w, x, y, age, rest, color);
            case WAVE -> wave(g, w, x, y, age, rest, color);
        }
    }

    private void dust(GuiGraphics g, Word w, int x, int y, float age, float in, int color) {
        Random r = new Random(seed + w.x * 31L + w.row);
        float loose = 1 - Mth.clamp(w.shown / 0.9f, 0, 1);
        for (int i = 0; i < w.text.length(); i++) {
            int wide = font.width(String.valueOf(w.text.charAt(i)));
            for (int m = 0; m < MOTES; m++) {
                float hx = r.nextFloat() * (wide - 1), hy = 1 + r.nextFloat() * 6;
                double a = r.nextDouble() * Math.PI * 2, turn = 0.03 + r.nextDouble() * 0.05;
                float far = (0.4f + r.nextFloat()) * 5.5f * loose, glow = 0.5f + r.nextFloat() * 0.5f;
                float mx = x + hx + (float) Math.cos(a + age * turn) * far;
                float my = y + hy + (float) Math.sin(a * 1.7 + age * turn) * far * 0.8f;
                float light = glow * (0.75f + 0.25f * (float) Math.sin(age * 0.2 + a * 5));
                dot(g, Math.round(mx), Math.round(my), 1, Ui.fade(color, in * light));
            }
            x += wide;
        }
    }

    private void bars(GuiGraphics g, Word w, int x, int y, float age, float in, int color) {
        Random r = new Random(seed + w.x * 31L + w.row);
        int end = x + font.width(w.text) - 1;
        for (; x < end; x += 2) {
            double a = r.nextDouble() * 6, much = 0.35 + r.nextDouble() * 0.65;
            int h = 1 + (int) Math.round((0.5 + 0.5 * Math.sin(age * 0.45 + a)) * 6 * much);
            dot(g, x, y + 4 - h / 2, h, Ui.fade(color, in));
        }
    }

    private void wave(GuiGraphics g, Word w, int x, int y, float age, float in, int color) {
        int end = x + font.width(w.text) - 1;
        for (; x < end; x++) {
            int up = (int) Math.round(2.6 * Math.sin(x / 2.6 - age * 0.3));
            dot(g, x, y + 4 + up, 1, Ui.fade(color, in));
        }
    }

    private static void dot(GuiGraphics g, int x, int y, int h, int color) {
        g.fill(x, y, x + 1, y + h, color);
    }
}
