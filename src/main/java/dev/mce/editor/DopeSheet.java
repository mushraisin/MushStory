package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.editor.BoneKeys.Mark;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The time scale of a pose editor (D45): a row for each bone that has keys, and one on top for whole
 * poses. Keys are picked by a click or a frame around them and moved in time.
 */
final class DopeSheet {
    interface Host {
        JsonArray keys();

        void keys(JsonArray next);

        int length();

        /** Where the way into a pose ends, 0 when there is none. */
        default int into() {
            return 0;
        }

        void length(int ticks);

        void seek(int t);

        /** Before a change that is one step to undo. */
        void begin();

        void pick(Part p);
    }

    static final int LEFT = 132;
    private static final int RULER = 13, ROW = 11, X = 8;

    private enum Hand {
        NONE,
        TIME,
        KEYS,
        END,
        FRAME
    }

    private final Host host;
    final Set<Mark> picked = new HashSet<>();
    private List<Part> rows = List.of();
    private int width, top, bottom, first, grabbed, by, endSpan;
    private double from, span; // the part of the time in sight; a span of 0 is all of it
    private Hand hand = Hand.NONE;
    private boolean moved;
    private JsonArray before;
    private Set<Mark> marks = Set.of();
    private double x0, y0, x1, y1;

    DopeSheet(Host host) {
        this.host = host;
    }

    void layout(int width, int top, int bottom) {
        this.width = width;
        this.top = top;
        this.bottom = bottom;
        rows = Part.ALL.stream().filter(p -> p.end() == null && has(p.id())).toList();
        first = Math.max(0, Math.min(first, rows.size() + 1 - shown()));
    }

    private boolean has(String id) {
        for (JsonElement k : host.keys()) if (PoseKeys.has(k.getAsJsonObject(), id)) return true;
        return false;
    }

    private int shown() {
        return Math.max(1, (bottom - top - RULER - 3) / ROW);
    }

    private double span() {
        return span > 0 ? span : endSpan > 0 ? endSpan : host.length();
    }

    float x(double t) {
        return (float) (LEFT + 8 + (t - from) * (width - LEFT - 32) / span());
    }

    int time(double x) {
        return (int) Math.round((x - LEFT - 8) * span() / (width - LEFT - 32) + from);
    }

    boolean over(double my) {
        return my >= top && my < bottom;
    }

    /** The row under the mouse: 0 is all bones, -1 none. */
    private int row(double my) {
        int r = (int) Math.floor((my - top - RULER) / ROW);
        return r < 0 || r >= shown() || r + first > rows.size() ? -1 : r + first;
    }

    private int y(int row) {
        return top + RULER + (row - first) * ROW;
    }

    /** The marks under the mouse: one bone, or all of a moment in the top row. */
    private List<Mark> at(double mx, double my) {
        int row = row(my);
        if (row < 0) return List.of();
        JsonObject best = null;
        double near = 5;
        for (JsonElement e : host.keys()) {
            JsonObject k = e.getAsJsonObject();
            double far = Math.abs(x(BoneKeys.time(k)) - mx);
            if (far >= near || row > 0 && !PoseKeys.has(k, rows.get(row - 1).id())) continue;
            near = far;
            best = k;
        }
        if (best == null) return List.of();
        int t = BoneKeys.time(best);
        return row == 0
                ? BoneKeys.at(host.keys(), t)
                : List.of(new Mark(rows.get(row - 1).id(), t));
    }

    // --- the mouse ---

    void click(double mx, double my, int button) {
        moved = false;
        if (mx < LEFT) {
            int row = row(my);
            if (row > 0) host.pick(rows.get(row - 1));
            return;
        }
        if (my < top + RULER) {
            boolean end = Math.abs(mx - x(host.length())) < 5;
            hand = end ? Hand.END : Hand.TIME;
            if (end) {
                host.begin();
                endSpan = (int) span();
            } else host.seek(time(mx));
            return;
        }
        List<Mark> here = at(mx, my);
        if (here.isEmpty()) {
            hand = Hand.FRAME;
            x0 = x1 = mx;
            y0 = y1 = my;
            if (!Mods.shift()) picked.clear();
            return;
        }
        boolean all = picked.containsAll(here);
        if (Mods.shift() && all) {
            here.forEach(picked::remove);
            return;
        }
        if (!all && !Mods.shift()) picked.clear();
        picked.addAll(here);
        int row = row(my);
        if (row > 0) host.pick(rows.get(row - 1));
        grabbed = here.get(0).t();
        host.seek(grabbed);
        hand = Hand.KEYS;
        by = 0;
        before = host.keys().deepCopy();
        marks = Set.copyOf(picked);
    }

    /** True while the mouse holds something of the scale. */
    boolean drag(double mx, double my) {
        switch (hand) {
            case NONE -> {
                return false;
            }
            case TIME -> host.seek(time(mx));
            case END -> host.length(Math.max(1, time(mx)));
            case FRAME -> {
                x1 = mx;
                y1 = my;
                moved |= Math.hypot(x1 - x0, y1 - y0) > 3;
            }
            case KEYS -> keys(time(mx) - grabbed);
        }
        return true;
    }

    /** Always from how the keys were before the drag, so passing over others does no harm. */
    private void keys(int to) {
        int earliest = marks.stream().mapToInt(Mark::t).min().orElse(0);
        to = Math.max(-earliest, to);
        if (to == by) return;
        if (!moved) host.begin();
        moved = true;
        by = to;
        host.keys(BoneKeys.shift(before, marks, by));
        picked.clear();
        picked.addAll(BoneKeys.moved(marks, by));
        host.seek(grabbed + by);
    }

    void release() {
        if (hand == Hand.FRAME && moved) frame();
        else if (hand == Hand.FRAME) host.seek(time(x0));
        endSpan = 0;
        hand = Hand.NONE;
    }

    private void frame() {
        for (int r = 1; r <= rows.size(); r++) {
            float y = y(r) + ROW / 2f;
            if (y < Math.min(y0, y1) || y > Math.max(y0, y1)) continue;
            String id = rows.get(r - 1).id();
            for (JsonElement e : host.keys()) {
                float x = x(BoneKeys.time(e));
                boolean in = x >= Math.min(x0, x1) && x <= Math.max(x0, x1);
                if (in && PoseKeys.has(e.getAsJsonObject(), id)) picked.add(new Mark(id, BoneKeys.time(e)));
            }
        }
    }

    /** The wheel goes through the rows, with Ctrl it brings the time nearer. */
    void scroll(double mx, int way) {
        if (!Mods.ctrl()) {
            first -= way;
            return;
        }
        double at = from + (mx - LEFT - 8) * span() / (width - LEFT - 32), all = host.length();
        double next = span() * (way > 0 ? 0.8 : 1.25);
        if (next >= all) {
            from = span = 0;
            return;
        }
        next = Math.max(10, next);
        from = Math.clamp(at - (at - from) * next / span(), 0, all - next);
        span = next;
    }

    // --- picked keys ---

    /** The picked keys, or all of the moment when none is. */
    Set<Mark> chosen(int time) {
        return picked.isEmpty() ? Set.copyOf(BoneKeys.at(host.keys(), time)) : Set.copyOf(picked);
    }

    void all() {
        picked.clear();
        for (JsonElement e : host.keys()) picked.addAll(BoneKeys.at(host.keys(), BoneKeys.time(e)));
    }

    void remove(int time) {
        Set<Mark> gone = chosen(time);
        if (gone.isEmpty()) return;
        host.begin();
        host.keys(BoneKeys.without(host.keys(), gone));
        picked.clear();
    }

    void paste(JsonArray copied, int time) {
        host.begin();
        host.keys(BoneKeys.paste(host.keys(), copied, time));
        picked.clear();
        for (JsonElement e : copied)
            for (Mark m : BoneKeys.at(copied, BoneKeys.time(e))) picked.add(new Mark(m.bone(), m.t() + time));
    }

    void ease(String ease, int time) {
        host.begin();
        host.keys(BoneKeys.ease(host.keys(), chosen(time), ease));
    }

    // --- drawing ---

    void render(GuiGraphics g, Font font, Part part, double mark, double mx, double my) {
        Ui.panel(g, X, top, width - 8, bottom);
        ruler(g, font);
        g.enableScissor(X + 1, top + RULER, width - 9, bottom - 1);
        List<Mark> hot = hand == Hand.NONE && over(my) && mx >= LEFT ? at(mx, my) : List.of();
        for (int r = first; r <= rows.size() && r < first + shown(); r++) row(g, font, r, part, hot);
        g.disableScissor();
        float at = x(mark);
        if (at >= LEFT && at <= width - 8) {
            Strokes.line(g, at, top + 3, at, bottom - 2, 1, Ui.text());
            Strokes.head(g, at - 4, top + 2, at + 4, top + 2, at, top + 8, Ui.text());
            g.flush();
        }
        if (hand == Hand.FRAME && moved) {
            int l = (int) Math.min(x0, x1), t = (int) Math.min(y0, y1);
            int r = (int) Math.max(x0, x1), b = (int) Math.max(y0, y1);
            g.fill(l, t, r, b, 0x24F0C27B);
            Ui.frame(g, l, t, r, b, Ui.gold());
        }
        if (rows.size() + 1 > shown()) {
            int h = shown() * ROW, all = rows.size() + 1, y = top + RULER + h * first / all;
            g.fill(width - 11, y, width - 10, y + h * shown() / all, Ui.muted());
        }
    }

    private void ruler(GuiGraphics g, Font font) {
        double room = (width - LEFT - 32) / span(); // units for a tick
        int step = 1;
        for (int s : new int[] {1, 2, 5, 10, 20, 40, 100, 200, 400, 1000, 2000, 5000}) {
            step = s;
            if (s * room >= 26) break;
        }
        for (int t = (int) Math.ceil(from / step) * step; t <= from + span() && t <= host.length(); t += step) {
            int x = Math.round(x(t));
            g.fill(x, top + RULER - 3, x + 1, bottom - 2, 0x18FFFFFF);
            if (x + 5 + font.width(String.valueOf(t)) < width - 9)
                g.drawString(font, String.valueOf(t), x + 4, top + 3, Ui.off(), false);
        }
        g.fill(X + 1, top + RULER - 1, width - 9, top + RULER, Ui.line());
        if (host.into() > 0) {
            int to = Math.round(x(host.into()));
            g.fill(Math.max(LEFT, Math.round(x(0))), top + 2, to, bottom - 2, 0x1CF0C27B);
            g.fill(to, top + 2, to + 1, bottom - 2, Ui.gold());
        }
        int end = Math.round(x(host.length()));
        if (end > width - 10) return;
        g.fill(end, top + 2, end + 2, bottom - 2, hand == Hand.END ? Ui.gold() : Ui.muted());
        g.fill(end + 2, top + RULER, width - 9, bottom - 2, 0x50000000);
    }

    private void row(GuiGraphics g, Font font, int r, Part part, List<Mark> hot) {
        int y = y(r);
        Part p = r == 0 ? null : rows.get(r - 1);
        boolean mine = p != null && p == part;
        if (mine) g.fill(X + 1, y, width - 9, y + ROW, Ui.fade(Ui.picked(), 0.7f));
        else if (r % 2 == 0) g.fill(X + 1, y, width - 9, y + ROW, 0x0CFFFFFF);
        Component name = p == null ? Component.translatable("mce.editor.pose.all") : p.name();
        g.drawString(
                font,
                Ui.fit(font, name.getString(), LEFT - X - 12),
                X + 6,
                y + 2,
                mine ? Ui.text() : p == null ? Ui.soft() : Ui.muted(),
                false);
        List<JsonObject> on = new ArrayList<>();
        for (JsonElement e : host.keys())
            if (p == null || PoseKeys.has(e.getAsJsonObject(), p.id())) on.add(e.getAsJsonObject());
        float mid = y + ROW / 2f;
        for (int i = 0; i + 1 < on.size(); i++) { // a bar where the bone really moves
            if (p == null || same(on.get(i), on.get(i + 1), p.id())) continue;
            float a = Math.max(LEFT, x(BoneKeys.time(on.get(i)))), b = x(BoneKeys.time(on.get(i + 1)));
            if (b > a) Strokes.line(g, a, mid, b, mid, 3, mine ? 0x50F0C27B : 0x308D93A8);
        }
        for (JsonObject k : on) {
            int t = BoneKeys.time(k);
            float x = x(t);
            if (x < LEFT - 2 || x > width - 10) continue;
            List<Mark> all = p == null ? BoneKeys.at(host.keys(), t) : List.of(new Mark(p.id(), t));
            boolean on2 = picked.containsAll(all), free = k.has("free");
            int color = on2
                    ? Ui.gold()
                    : hot.equals(all) ? Ui.text() : free ? Ui.off() : p == null ? Ui.soft() : 0xFFB4BAD0;
            key(
                    g,
                    x,
                    mid,
                    on2 ? 4.4f : 3.8f,
                    color,
                    k.has("ease") ? k.get("ease").getAsString() : "");
        }
        g.flush();
    }

    private static boolean same(JsonObject a, JsonObject b, String id) {
        for (String part : Part.FIELDS) {
            JsonElement x = a.has(part) ? a.getAsJsonObject(part).get(id) : null;
            JsonElement y = b.has(part) ? b.getAsJsonObject(part).get(id) : null;
            if (x != null && y != null && !x.equals(y)) return false;
        }
        return true;
    }

    /** The shape tells how it goes on: a square stays or goes evenly, a circle runs through, a diamond stops. */
    private static void key(GuiGraphics g, float x, float y, float r, int color, String ease) {
        if (ease.equals("smooth")) {
            Ui.disc(g, x, y, r - 0.4f, color);
            return;
        }
        float s = r * 0.75f;
        boolean flat = ease.equals("linear") || ease.equals("step");
        float[] q = flat
                ? new float[] {x - s, y - s, x - s, y + s, x + s, y + s, x + s, y - s}
                : new float[] {x, y - r, x - r, y, x, y + r, x + r, y};
        Strokes.quad(g, q, color, color, color, color);
        for (int i = 0; i < 4; i++) {
            int k = (i + 1) % 4;
            Strokes.line(g, q[2 * i], q[2 * i + 1], q[2 * k], q[2 * k + 1], 0.5f, color);
        }
    }
}
