package dev.mce.editor;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.timeline.Loudness;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;

/** How things on the scale of a scene are drawn (D184): bars, points, pictures of shots. */
final class CutPaint {
    /** Half of a point. */
    static final float POINT = 3.5f;

    private CutPaint() {}

    /** Seconds with as many numbers as {@code step} between two marks needs. */
    static String seconds(double ticks, int step) {
        double s = ticks / 20;
        if (s >= 60) return String.format(Locale.ROOT, "%d:%02d", (int) s / 60, (int) s % 60);
        return step % 20 == 0
                ? String.valueOf((int) Math.round(s))
                : String.format(Locale.ROOT, step % 10 == 0 ? "%.1f" : "%.2f", s);
    }

    static void diamond(GuiGraphics g, float x, float y, float r, int color) {
        g.flush();
        VertexConsumer b = g.bufferSource().getBuffer(RenderType.gui());
        var m = g.pose().last().pose();
        b.addVertex(m, x - r, y, 0).setColor(color);
        b.addVertex(m, x, y + r, 0).setColor(color);
        b.addVertex(m, x + r, y, 0).setColor(color);
        b.addVertex(m, x, y - r, 0).setColor(color);
        g.flush();
    }

    /** A key that is only a moment. */
    static void point(GuiGraphics g, float x, float y, int color, boolean picked, boolean hot) {
        diamond(g, x, y, POINT + (picked ? 1.5f : 1), picked ? Ui.gold() : 0xFF10131C);
        diamond(g, x, y, POINT + (hot ? 0.5f : 0), picked ? 0xFFFFFFFF : hot ? Ui.mix(color, -1, 0.4f) : color);
    }

    /** A key that goes on: a bar with its words, and with handles at its ends when it is picked. */
    static void bar(
            GuiGraphics g,
            Font font,
            int x0,
            int x1,
            int y0,
            int y1,
            int color,
            Icon icon,
            String words,
            boolean picked,
            boolean hot,
            boolean pulls) {
        int dark = Ui.mix(0xFF141824, color, 0.4f), low = Ui.mix(0xFF141824, color, hot || picked ? 0.36f : 0.28f);
        g.fillGradient(x0, y0, x1, y1, dark, low);
        g.fill(x0, y0, Math.min(x1, x0 + 2), y1, color);
        int at = x0 + 5, room = x1 - at - 2;
        if (icon != null && room >= 9) {
            icon.draw(g, at + 3.5f, (y0 + y1) / 2f, 8, 0, Ui.mix(color, -1, 0.3f), false);
            at += 10;
            room -= 10;
        }
        if (room > 8) {
            String s = Ui.fit(font, words, room);
            g.drawString(font, s, at, y0 + (y1 - y0 - 7) / 2, picked || hot ? 0xFFFFFFFF : Ui.text(), false);
        }
        if (!picked) return;
        Ui.frame(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, Ui.gold());
        if (!pulls) return;
        for (int x : new int[] {x0 - 2, x1}) {
            g.fill(x, y0 + 1, x + 2, y1 - 1, Ui.gold());
        }
    }

    /** A sound: how loud it is at each moment, and its beat at the lower edge (D186). */
    static void sound(
            GuiGraphics g, Font font, CutView v, CutRows.Item i, int x0, int x1, int y, boolean picked, boolean hot, int color) {
        int y1 = y + v.tall(i), tall = y1 - y;
        Loudness line = SoundLine.of(i.key());
        double most = Math.min(1, line.volume());
        g.fill(x0, y, x1, y1, Ui.mix(0xFF141824, color, hot || picked ? 0.26f : 0.18f));
        SoundWave w = SoundWaves.of(i.key());
        int wave = Ui.mix(0xFF141824, color, picked ? 0.72f : 0.56f);
        for (int x = Math.max(x0, v.names()); x < Math.min(x1, v.width); x++) {
            double a = v.scale.at(x), b = v.scale.at(x + 1);
            float loud = 0;
            for (double t = a; t < b || t == a; t += Math.max(0.5, (b - a) / 8)) loud = Math.max(loud, SoundWaves.loud(i.key(), w, t));
            int h = (int) Math.round(loud * tall * most * SoundLine.at(line, i.key(), a));
            if (h > 0) g.fill(x, y1 - h, x + 1, y1, wave);
        }
        g.fill(x0, y, Math.min(x1, x0 + 2), y1, color);
        double gap = w.bpm() > 0 ? 1200 / w.bpm() * v.scale.unit() : 0;
        if (gap >= 3)
            for (double t : SoundWaves.beats(i.key())) {
                int x = v.scale.x(t);
                if (x > v.names() && x < v.width) g.fill(x, y1 - (gap > 8 ? 4 : 2), x + 1, y1, 0xFFFFFFFF);
            }
        int from = Math.max(x0, v.names()) + 5, room = Math.min(x1, v.width) - from - 2;
        if (room > 24) {
            int words = y1 - (CutView.ROW - 2 + 7) / 2; // under the line of a tall one
            Icon.SOUND.draw(g, from + 3.5f, words + 3.5f, 8, 0, Ui.mix(color, -1, 0.5f), false);
            String s = Ui.fit(font, i.words(), Math.min(110, room - 10));
            g.drawString(font, s, from + 10, words, 0xFFFFFFFF, true);
        }
        if (!picked) return;
        Ui.frame(g, x0 - 1, y - 1, x1 + 1, y1 + 1, Ui.gold());
        for (int x : new int[] {x0 - 2, x1}) g.fill(x, y + 1, x + 2, y1 - 1, Ui.gold());
    }

    /** The mark of the time under the numbers, with the time in it. */
    static void now(GuiGraphics g, Font font, int x, int top, int bottom, double time) {
        String s = String.format(Locale.ROOT, "%.1f", time / 20);
        int w = font.width(s) + 5;
        g.fill(x, top + 9, x + 1, bottom, 0xFFFFFFFF);
        g.fillGradient(x - w / 2, top, x - w / 2 + w, top + 10, 0xFFFBF6EC, 0xFFD8D0C0);
        g.drawString(font, s, x - w / 2 + 3, top + 1, 0xFF1C2030, false);
    }

    /** One shot: its pictures side by side, its number and what the camera does below. */
    static void shot(
            GuiGraphics g,
            Font font,
            CutThumbs pictures,
            Shots.Shot s,
            String words,
            int x0,
            int x1,
            int left,
            int right,
            int y0,
            int y1,
            boolean picked,
            boolean hot) {
        int foot = y1 - CutView.FOOT, tall = foot - y0, wide = tall * 16 / 9;
        g.fill(x0, y0, x1, foot, 0xFF10131C);
        for (int x = x0; x < x1; x += wide) {
            if (x + wide < left || x > right) continue;
            boolean end = !s.still() && x + wide / 2 > (x0 + x1) / 2;
            pictures.draw(g, s, end, x, y0, Math.min(x1, x + wide), foot);
            g.fill(x, y0, x + 1, foot, 0x60000000);
        }
        if (hot && !picked) g.fill(x0, y0, x1, foot, Ui.HOVER);
        g.fill(x0, foot, x1, y1, picked ? 0xFF5C4828 : 0xFF33291A);
        int at = Math.max(x0, left) + 4, room = Math.min(x1, right) - at - 3;
        String n = s.number() + " ";
        if (room > font.width(n)) {
            g.drawString(font, n, at, foot + 4, Ui.gold(), false);
            int w = font.width(n);
            if (room - w > 14)
                g.drawString(font, Ui.fit(font, words, room - w), at + w, foot + 4, picked ? Ui.text() : Ui.soft(), false);
        }
        if (picked) {
            Ui.frame(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, Ui.gold());
        } else {
            g.fill(x1 - 1, y0, x1, y1, 0xFF0B0D14);
        }
    }
}
