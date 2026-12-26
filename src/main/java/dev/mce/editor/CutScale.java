package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Mods;
import java.util.List;

/** Time across the screen (D184): how much of a scene is seen, and what a pulled key sticks to. */
final class CutScale {
    /** Dots the mouse may be away from something to stick to it. */
    private static final int STICK = 5;

    private static final double CLOSEST = 8; // units for one tick
    private static final int END = 14;

    private int left, right;
    private double first, unit = 1;
    /** All of the scene is on the screen, also when it becomes longer. */
    private boolean all = true;
    /** The magnet. */
    boolean sticks = true;
    /** Where a pulled key sticks now, or -1. */
    int guide = -1;

    void layout(int left, int right, int duration, boolean still) {
        this.left = left;
        this.right = right;
        double fit = fit(duration);
        if (all && !still) {
            unit = Math.min(CLOSEST, fit);
            first = 0;
        }
        unit = Math.clamp(unit, Math.min(CLOSEST, fit) * 0.8, CLOSEST);
        if (!still) first = Math.clamp(first, 0, Math.max(0, duration - (room() - 30) / unit));
    }

    private double fit(int duration) {
        return (double) (room() - END) / Math.max(20, duration);
    }

    private int room() {
        return Math.max(60, right - left);
    }

    int left() {
        return left;
    }

    int right() {
        return right;
    }

    int x(double tick) {
        return left + (int) Math.round((tick - first) * unit);
    }

    int time(double mx) {
        return Math.max(0, (int) Math.round((mx - left) / unit + first));
    }

    /** The moment at a dot of the screen, also between two ticks. */
    double at(double x) {
        return (x - left) / unit + first;
    }

    boolean seen(int x) {
        return x >= left - 6 && x < right;
    }

    double unit() {
        return unit;
    }

    /** Closer or farther, with what is under the mouse staying there. */
    void zoom(double by, double mx) {
        double at = (mx - left) / unit + first;
        all = false;
        unit = Math.min(CLOSEST, unit * Math.pow(1.25, by));
        first = at - (mx - left) / unit;
    }

    void whole() {
        all = true;
    }

    boolean isWhole() {
        return all;
    }

    void scroll(double units) {
        all = false;
        first += units / unit;
    }

    /** The time mark stays on the screen while the scene plays. */
    void follow(double time) {
        if (all) return;
        double x = (time - first) * unit;
        if (x < 0 || x > room() - 24) first = Math.max(0, time - 24 / unit);
    }

    /** Ticks between two numbers of the ruler. */
    int step() {
        for (int s : new int[] {5, 10, 20, 40, 100, 200, 400, 600, 1200, 2400}) if (s * unit >= 36) return s;
        return 6000;
    }

    /**
     * The nearest moment worth sticking to: where something else begins or ends, the time mark, quarters of a second.
     * With Shift, or without the magnet, any tick.
     *
     * @param points moments of what is not pulled
     * @param offsets where else what is pulled has a beginning or an end, from {@code time}
     */
    int stick(int time, List<Integer> points, int[] offsets) {
        guide = -1;
        if (!sticks || Mods.shift()) return Math.max(0, time);
        double best = STICK / unit;
        int by = Integer.MIN_VALUE;
        for (int off : offsets)
            for (int p : points) {
                double far = Math.abs(time + off - p);
                if (far >= best) continue;
                best = far;
                by = p - off;
                guide = p;
            }
        if (by != Integer.MIN_VALUE) return Math.max(0, by);
        return Math.max(0, unit > 3 ? time : Math.round(time / 5f) * 5);
    }

    /** Beginnings and ends of all that is not picked, and the time mark. */
    static List<Integer> points(JsonObject scene, Picks picks, int now) {
        java.util.Set<Integer> out = new java.util.TreeSet<>();
        out.add(0);
        out.add(SceneKeys.duration(scene));
        if (now >= 0) out.add(now);
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var e : SceneKeys.keys(scene, t)) {
                JsonObject k = e.getAsJsonObject();
                if (picks.has(k)) continue;
                out.add(Shots.time(k));
                out.add(Shots.time(k) + SceneKeys.length(k));
            }
        return List.copyOf(out);
    }
}
