package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.TrackKey.Level;
import dev.mce.runtime.timeline.Loudness;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The line of loudness over the wave of a picked sound (D188). Its two upper ends are pulled inwards for coming and
 * going softly; points on it make the sound louder and quieter where the author wants.
 */
final class SoundLine {
    /** How much taller a picked sound is than others. */
    static final int MORE = 27;

    enum Grip {
        POINT,
        IN,
        OUT,
        LINE
    }

    /** @param number of a point, or -1 */
    record Hold(Grip grip, int number) {}

    /** The bar of a sound on the screen. */
    record Box(int x0, int x1, int y0, int y1) {
        float y(double loud) {
            return (float) (y1 - 2 - Math.clamp(loud, 0, 1) * (y1 - y0 - 5));
        }

        double loud(double y) {
            return Math.clamp((y1 - 2 - y) / (y1 - y0 - 5), 0, 1);
        }
    }

    private SoundLine() {}

    // --- the numbers in the key ---

    static Loudness of(JsonObject key) {
        double volume = key.has("volume") ? key.get("volume").getAsDouble() : 1;
        return new Loudness(volume, SceneKeys.number(key, "fadeIn"), SceneKeys.number(key, "fadeOut"), levels(key));
    }

    static List<Level> levels(JsonObject key) {
        List<Level> out = new ArrayList<>();
        if (key.get("levels") instanceof JsonArray a)
            for (JsonElement e : a)
                if (e instanceof JsonObject o && o.has("volume")) out.add(new Level(SceneKeys.number(o, "t"), o.get("volume").getAsFloat()));
        out.sort(Comparator.comparingInt(Level::t));
        return out;
    }

    static void levels(JsonObject key, List<Level> to) {
        if (to.isEmpty()) {
            key.remove("levels");
            return;
        }
        JsonArray a = new JsonArray();
        for (Level l : to) {
            JsonObject o = new JsonObject();
            o.addProperty("t", l.t());
            o.addProperty("volume", Math.round(l.volume() * 100) / 100.0);
            a.add(o);
        }
        key.add("levels", a);
    }

    /** What is heard at a moment of the scene as a share of the whole volume, 0..1. */
    static double at(Loudness l, JsonObject key, double time) {
        double age = time - Shots.time(key);
        return l.volume() <= 0 ? 0 : l.at(age, key.has("ticks") || l.out() > 0 ? SoundWaves.till(key) - Shots.time(key) : -1) / l.volume();
    }

    /** A new point where the line is now. */
    static int add(JsonObject key, int time) {
        List<Level> all = levels(key);
        int t = Math.max(0, time - Shots.time(key));
        Level mine = new Level(t, (float) of(key).level(t));
        all.removeIf(l -> l.t() == t);
        all.add(mine);
        all.sort(Comparator.comparingInt(Level::t));
        levels(key, all);
        return all.indexOf(mine);
    }

    static void drop(JsonObject key, int number) {
        List<Level> all = levels(key);
        if (number < 0 || number >= all.size()) return;
        all.remove(number);
        levels(key, all);
    }

    /** The beginning of a sound has moved by {@code by} ticks, its points stay where they were heard. */
    static void begin(JsonObject key, int by) {
        List<Level> was = levels(key), now = new ArrayList<>();
        if (was.isEmpty() || by == 0) return;
        float first = (float) of(key).level(by);
        for (Level l : was) if (l.t() - by >= 0) now.add(new Level(l.t() - by, l.volume()));
        if (now.size() < was.size() && (now.isEmpty() || now.getFirst().t() > 0)) now.addFirst(new Level(0, first));
        levels(key, now);
    }

    // --- the mouse ---

    /** Where its end is pulled from: there, or where the scene is over before it. */
    private static int end(CutView v, JsonObject key) {
        return Math.min(SoundWaves.till(key), SceneKeys.duration(v.tree.doc));
    }

    private static float inX(CutView v, JsonObject key) {
        return v.scale.x(Shots.time(key) + SceneKeys.number(key, "fadeIn")) + 5;
    }

    private static float outX(CutView v, JsonObject key) {
        return v.scale.x(end(v, key) - (key.has("ticks") ? SceneKeys.number(key, "fadeOut") : 0)) - 6;
    }

    /** What of the line is under the mouse, or null. */
    static Hold find(CutView v, JsonObject key, Box b, double mx, double my) {
        List<Level> all = levels(key);
        for (int i = 0; i < all.size(); i++)
            if (Math.hypot(mx - v.scale.x(Shots.time(key) + all.get(i).t()) - 0.5, my - b.y(all.get(i).volume())) <= 5) return new Hold(Grip.POINT, i);
        if (my < b.y0 + 7) {
            if (Math.abs(mx - inX(v, key)) <= 5) return new Hold(Grip.IN, -1);
            if (Math.abs(mx - outX(v, key)) <= 5) return new Hold(Grip.OUT, -1);
        }
        if (mx < b.x0 + 3 || mx >= b.x1 - 3) return null;
        return Math.abs(my - b.y(at(of(key), key, v.scale.at(mx)))) <= 3 ? new Hold(Grip.LINE, -1) : null;
    }

    /**
     * Pulls what is held to a moment and a height.
     *
     * @param was how it was when it was taken
     */
    static void pull(CutView v, JsonObject key, Hold h, List<Level> was, int time, double loud, double by) {
        int t = time - Shots.time(key), end = end(v, key);
        switch (h.grip) {
            case IN -> number(key, "fadeIn", Math.clamp(t, 0, Math.max(0, end - Shots.time(key))));
            case OUT -> {
                // heard as it is drawn: silent where the bar ends, not somewhere after the scene
                key.addProperty("ticks", end - Shots.time(key));
                number(key, "fadeOut", Math.clamp(end - time, 0, end - Shots.time(key)));
            }
            case POINT -> {
                List<Level> all = new ArrayList<>(was);
                int n = h.number, least = n == 0 ? 0 : all.get(n - 1).t() + 1;
                int most = n + 1 < all.size() ? all.get(n + 1).t() - 1 : Math.max(least, end - Shots.time(key));
                all.set(n, new Level(Math.clamp(t, least, Math.max(least, most)), step(loud)));
                levels(key, all);
            }
            case LINE -> { // both points beside it, or the whole sound
                List<Level> all = new ArrayList<>(was);
                if (all.isEmpty()) all.add(new Level(0, 1));
                int right = 0;
                while (right < all.size() && all.get(right).t() <= t - 0) right++;
                for (int n = Math.max(0, right - 1); n <= Math.min(right, all.size() - 1); n++) {
                    Level l = all.get(n);
                    all.set(n, new Level(l.t(), step(l.volume() + by)));
                }
                levels(key, all);
            }
        }
    }

    private static float step(double loud) {
        return Math.round(Math.clamp(loud, 0, 1) * 50) / 50f;
    }

    private static void number(JsonObject key, String field, int v) {
        if (v <= 0) key.remove(field);
        else key.addProperty(field, v);
    }

    // --- how it looks ---

    static void render(GuiGraphics g, CutView v, JsonObject key, Box b, Hold on) {
        Loudness l = of(key);
        int from = Math.max(b.x0, v.names()), till = Math.min(b.x1, v.width);
        boolean lit = on != null && on.grip == Grip.LINE;
        float last = b.y(at(l, key, v.scale.at(from)));
        for (int x = from; x < till; x++) {
            float y = b.y(at(l, key, v.scale.at(x + 1)));
            int y0 = Math.round(Math.min(last, y)), y1 = Math.max(y0 + 1, Math.round(Math.max(last, y)));
            g.fill(x, y0, x + 1, y1 + 1, 0x90000000);
            g.fill(x, y0, x + 1, y1, lit ? 0xFFFFFFFF : Ui.gold());
            last = y;
        }
        grip(g, v, inX(v, key), b.y0 + 3.5f, on != null && on.grip == Grip.IN);
        grip(g, v, outX(v, key), b.y0 + 3.5f, on != null && on.grip == Grip.OUT);
        List<Level> all = levels(key);
        for (int i = 0; i < all.size(); i++) {
            int x = v.scale.x(Shots.time(key) + all.get(i).t());
            if (x > v.names() && x < v.width)
                CutPaint.point(g, x + 0.5f, b.y(all.get(i).volume()), Ui.gold(), false, on != null && on.grip == Grip.POINT && on.number == i);
        }
    }

    private static void grip(GuiGraphics g, CutView v, float x, float y, boolean hot) {
        if (x <= v.names() || x >= v.width) return;
        int x0 = Math.round(x) - 3, y0 = Math.round(y) - 3;
        g.fill(x0 - 1, y0 - 1, x0 + 7, y0 + 7, 0xFF10131C);
        g.fill(x0, y0, x0 + 6, y0 + 6, hot ? 0xFFFFFFFF : Ui.gold());
    }
}
