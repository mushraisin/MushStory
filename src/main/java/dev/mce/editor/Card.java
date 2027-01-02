package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/**
 * A panel in the right column of an editor made of a few simple parts (D184): tiles with pictures, choices, sliders. It
 * is put together anew in every frame, so it always shows what is there now.
 */
final class Card {
    static final int WIDTH = KeyPanel.WIDTH, HEAD = 18;
    private static final int TILE = 27, ROW = 15, VALUE = 84, MARK = 16;

    /** One part; what it does not have is null. */
    private record Part(
            String kind,
            String words,
            Icon icon,
            String value,
            boolean on,
            double part,
            Runnable does,
            DoubleConsumer pulls,
            double step,
            int x,
            int y,
            int w,
            int h) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /** How wide it is; tiles share that by three. */
    int wide = WIDTH;

    private List<Part> parts = List.of(), next = new ArrayList<>();
    /** Small pictures in the head, for a card that is only a line; the one under the hand is said in words. */
    private final List<Part> marks = new ArrayList<>();
    private String title = "";
    private Icon icon;
    private int left, top, bottom, at, tiles;
    /** Takes away or copies what the card is about; null where that makes no sense. */
    private Runnable remove, copy;

    private Part held;
    /** Called once before a slider is pulled. */
    private Runnable remember = () -> {};

    private boolean on, fresh;

    void begin(int left, int top, String title, Icon icon) {
        this.left = left;
        this.top = top;
        this.title = title;
        this.icon = icon;
        remove = copy = null;
        marks.clear();
        next = new ArrayList<>();
        at = top + HEAD + 2;
        tiles = 0;
        on = true;
    }

    /** There is no such card now. */
    void none() {
        on = false;
        parts = List.of();
        marks.clear();
        bottom = top;
    }

    Card keep(Runnable copy, Runnable remove, Runnable remember) {
        this.copy = copy;
        this.remove = remove;
        this.remember = remember;
        return this;
    }

    private void part(
            String kind, String words, Icon i, String value, boolean on, double p, Runnable r, DoubleConsumer d, double step, int h) {
        rows();
        next.add(new Part(kind, words, i, value, on, p, r, d, step, left + 4, at, wide - 8, h));
        at += h;
    }

    private void rows() {
        if (tiles % 3 != 0) at += TILE + 2;
        tiles = 0;
    }

    void tile(Icon i, String words, boolean on, Runnable does) {
        int w = (wide - 12) / 3, x = left + 5 + tiles % 3 * (w + 1);
        next.add(new Part("tile", words, i, "", on, 0, does, null, 0, x, at, w - 1, TILE));
        if (++tiles % 3 == 0) at += TILE + 2;
    }

    /** A tile with colours instead of a picture: from the top down, then a light in it. */
    void colors(int[] tones, String words, boolean on, Runnable does) {
        int w = (wide - 12) / 3, x = left + 5 + tiles % 3 * (w + 1);
        String all = tones[0] + " " + tones[1] + " " + tones[2] + " " + tones[3];
        next.add(new Part("colors", words, null, all, on, 0, does, null, 0, x, at, w - 1, TILE));
        if (++tiles % 3 == 0) at += TILE + 2;
    }

    void mark(Icon i, String words, Runnable does) {
        int n = marks.size() + 1;
        marks.add(new Part("mark", words, i, "", false, 0, does, null, 0, left + wide - 2 - n * MARK, top + 1, MARK, HEAD - 2));
    }

    /** Where the tile or the mark with these words is, or null. */
    ScreenRectangle where(String words) {
        for (Part p : marks) if (p.words.equalsIgnoreCase(words)) return new ScreenRectangle(p.x, p.y, p.w, p.h);
        for (Part p : parts)
            if (p.kind.matches("tile|colors|choice|button") && p.words.equalsIgnoreCase(words)) return new ScreenRectangle(p.x, p.y, p.w, p.h);
        return null;
    }

    /** The first of some cards that has it. */
    static Optional<ScreenRectangle> told(String words, Card... of) {
        return java.util.Arrays.stream(of).filter(c -> c.on).map(c -> c.where(words)).filter(java.util.Objects::nonNull).findFirst();
    }

    void line(String words) {
        part("line", words, null, "", false, 0, null, null, 0, 12);
    }

    /** A value picked from a list. */
    void choice(String words, String value, Runnable opens) {
        part("choice", words, null, value, false, 0, opens, null, 0, ROW);
    }

    /** A value pulled between two ends; {@code part} from 0 to 1. */
    void slider(String words, String value, double part, DoubleConsumer pulls) {
        slider(words, value, part, 1.0 / SLIDE, pulls);
    }

    /** @param step the smallest part of the way it can go: that far the wheel takes it */
    void slider(String words, String value, double part, double step, DoubleConsumer pulls) {
        part("slider", words, null, value, false, Math.clamp(part, 0, 1), null, pulls, step, ROW);
    }

    void button(Icon i, String words, Runnable does) {
        part("button", words, i, "", false, 0, does, null, 0, ROW);
    }

    /** All parts are there. */
    void end() {
        rows();
        parts = next;
        bottom = parts.isEmpty() ? top + HEAD : at + 4;
    }

    int bottom() {
        return bottom;
    }

    boolean over(double mx, double my) {
        return on && mx >= left && mx < left + wide && my >= top && my < bottom;
    }

    boolean click(double mx, double my) {
        if (!over(mx, my)) return false;
        if (my < top + HEAD) {
            for (Part p : marks) if (p.has(mx, my)) p.does.run();
            if (remove != null && mx >= left + wide - 16) remove.run();
            else if (copy != null && mx >= left + wide - 30 && mx < left + wide - 16) copy.run();
            return true;
        }
        for (Part p : parts)
            if (p.has(mx, my)) {
                if (p.pulls != null) {
                    held = p;
                    fresh = true;
                    drag(mx);
                } else if (p.does != null) p.does.run();
                return true;
            }
        return true;
    }

    private int track(Part p) {
        return p.x + p.w - VALUE;
    }

    private static final int SLIDE = VALUE - 30;

    boolean drag(double mx) {
        if (held == null) return false;
        if (fresh) remember.run();
        fresh = false;
        held.pulls.accept(Math.clamp((mx - track(held)) / SLIDE, 0, 1));
        return true;
    }

    void release() {
        held = null;
    }

    /** The wheel over a slider: one step at a time, for what the hand is too coarse for. */
    boolean scroll(double mx, double my, double dy) {
        if (held != null || !over(mx, my)) return false;
        for (Part p : parts) {
            if (p.pulls == null || !p.has(mx, my)) continue;
            long now = System.currentTimeMillis();
            if (now - wheel > 1000) remember.run(); // one turn of the wheel is undone at once
            wheel = now;
            p.pulls.accept(Math.clamp(p.part + Math.signum(dy) * p.step, 0, 1));
            return true;
        }
        return false;
    }

    private long wheel;

    static String number(double v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (!on) return;
        Ui.panel(g, left, top, left + wide, bottom);
        icon.draw(g, left + 5, top + 5, Ui.gold());
        String said = title;
        for (Part p : marks) {
            boolean hot = p.has(mx, my);
            if (hot) said = p.words;
            p.icon.draw(g, p.x + p.w / 2f, p.y + 8, 9, 0, hot ? 0xFFFFFFFF : Ui.soft(), false);
        }
        int room = wide - (marks.isEmpty() ? 52 : 22 + marks.size() * MARK);
        g.drawString(font, Ui.fit(font, said, room), left + 18, top + 6, Ui.gold(), false);
        boolean head = over(mx, my) && my < top + HEAD;
        if (copy != null)
            Icon.COPY.draw(g, left + wide - 28, top + 5, head && mx >= left + wide - 30 && mx < left + wide - 16 ? 0xFFFFFFFF : Ui.soft());
        if (remove != null)
            Icon.TRASH.draw(g, left + wide - 14, top + 5, head && mx >= left + wide - 16 ? 0xFFFFFFFF : Ui.red());
        for (Part p : parts) draw(g, font, p, held == null ? p.has(mx, my) : held.words.equals(p.words));
    }

    private void draw(GuiGraphics g, Font font, Part p, boolean hot) {
        int x1 = p.x + p.w;
        switch (p.kind) {
            case "tile" -> {
                g.fillGradient(p.x, p.y, x1, p.y + p.h, p.on ? 0xFF5C4A2C : hot ? 0xFF323A55 : 0xFF283046, p.on ? 0xFF382E1E : 0xFF1B1F2E);
                Ui.frame(g, p.x, p.y, x1, p.y + p.h, p.on ? Ui.gold() : hot ? Ui.soft() : Ui.line());
                p.icon.draw(g, p.x + p.w / 2f, p.y + 9, 9, 0, p.on ? Ui.gold() : hot ? 0xFFFFFFFF : Ui.soft(), false);
                String s = Ui.fit(font, p.words, p.w - 2);
                g.drawString(font, s, p.x + (p.w - font.width(s) + 1) / 2, p.y + 16, p.on ? Ui.gold() : Ui.text(), false);
            }
            case "colors" -> {
                int[] c = java.util.Arrays.stream(p.value.split(" ")).mapToInt(v -> 0xFF000000 | Integer.parseInt(v)).toArray();
                int foot = p.y + 15;
                g.fill(p.x, p.y, x1, p.y + p.h, p.on ? 0xFF382E1E : 0xFF1B1F2E);
                g.fillGradient(p.x, p.y, x1, p.y + 7, c[0], c[1]);
                g.fillGradient(p.x, p.y + 7, x1, foot, c[1], c[2]);
                if (c[3] != 0xFF000000) g.fill(p.x + 7, foot - 4, p.x + 11, foot, c[3]);
                Ui.frame(g, p.x, p.y, x1, p.y + p.h, p.on ? Ui.gold() : hot ? Ui.soft() : Ui.line());
                String s = Ui.fit(font, p.words, p.w - 2);
                g.drawString(font, s, p.x + (p.w - font.width(s) + 1) / 2, p.y + 17, p.on ? Ui.gold() : Ui.text(), false);
            }
            case "line" -> g.drawString(font, Ui.fit(font, p.words, p.w), p.x + 2, p.y + 2, Ui.muted(), false);
            case "choice" -> {
                int x = track(p);
                g.drawString(font, Ui.fit(font, p.words, x - p.x - 6), p.x + 2, p.y + 4, Ui.soft(), false);
                g.fill(x, p.y + 1, x1, p.y + p.h - 1, 0xFF0D1018);
                Ui.frame(g, x, p.y + 1, x1, p.y + p.h - 1, hot ? Ui.gold() : Ui.line());
                g.drawString(font, Ui.fit(font, p.value, VALUE - 16), x + 4, p.y + 4, Ui.text(), false);
                Icon.OPEN.draw(g, x1 - 11, p.y + 3, hot ? Ui.gold() : Ui.muted());
            }
            case "slider" -> {
                int x = track(p), end = Math.min(x + SLIDE, x1 - font.width(p.value) - 5), k = Math.min(x + (int) Math.round(p.part * SLIDE), Math.max(x, end - 2)); // long words have room
                g.drawString(font, Ui.fit(font, p.words, x - p.x - 6), p.x + 2, p.y + 4, Ui.soft(), false);
                g.fill(x, p.y + 6, end, p.y + 8, 0xFF3A435E);
                g.fill(x, p.y + 6, k, p.y + 8, Ui.gold());
                g.fill(k - 2, p.y + 2, k + 2, p.y + 12, hot ? 0xFFFFFFFF : Ui.text());
                g.drawString(font, p.value, x1 - font.width(p.value) - 1, p.y + 4, Ui.text(), false);
            }
            default -> {
                p.icon.draw(g, p.x + 2, p.y + 3, hot ? 0xFFFFFFFF : Ui.green());
                g.drawString(font, Ui.fit(font, p.words, p.w - 16), p.x + 15, p.y + 4, hot ? Ui.gold() : Ui.soft(), false);
            }
        }
    }
}
