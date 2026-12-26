package dev.mce.runtime.timeline;

import dev.mce.data.model.TrackKey;
import java.util.List;

/**
 * How loud a sound of a scene is at each moment (D188): it comes, goes on and goes away softly, and between the points
 * the author has set it gets louder and quieter. The editor draws the same line that is heard.
 */
public record Loudness(double volume, int in, int out, List<TrackKey.Level> levels) {
    public static Loudness of(TrackKey.Audio a) {
        return new Loudness(a.volume(), a.fadeIn(), a.fadeOut(), a.levels());
    }

    /**
     * @param age ticks since the sound has begun
     * @param till its last tick, or less than 0 when nobody knows it yet
     */
    public double at(double age, double till) {
        double v = volume * level(age);
        if (in > 0) v *= soft(age / in);
        if (out > 0 && till >= 0) v *= soft((till - age) / out);
        return v;
    }

    /** What the points say, 1 without any. */
    public double level(double age) {
        if (levels.isEmpty()) return 1;
        TrackKey.Level a = levels.getFirst();
        if (age <= a.t()) return a.volume();
        for (TrackKey.Level b : levels) {
            if (age < b.t()) return a.volume() + (b.volume() - a.volume()) * soft((age - a.t()) / (b.t() - a.t()));
            a = b;
        }
        return a.volume();
    }

    /** 0..1 without a jerk at either end. */
    public static double soft(double x) {
        double u = Math.clamp(x, 0, 1);
        return u * u * (3 - 2 * u);
    }
}
