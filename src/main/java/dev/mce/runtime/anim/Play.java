package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;

/**
 * One animation being played: when it started and how. Everything else follows from the clock,
 * so every client shows the same moment.
 */
public record Play(AnimDef def, double start, boolean loop, double speed, double from) {
    public Play(AnimDef def, double start, boolean loop, double speed) {
        this(def, start, loop, speed, 0);
    }

    /** Somebody who is in the pose already. */
    public static Play inside(AnimDef def, double start) {
        return new Play(def, start, true, 1, def.into());
    }

    public Play(AnimDef def, double start) {
        this(def, start, def.loop(), 1);
    }

    /** Ticks into the animation, inside its length. */
    public double time(double now) {
        return def.at(total(now), loop);
    }

    /** Ticks played since the start, not wrapped by the loop. */
    public double total(double now) {
        return Math.max(0, now - start) * speed + from;
    }

    public boolean over(double now) {
        return !loop && !def.hold() && total(now) >= def.length();
    }

    /** How strongly it shows: slides in at the start and, when it ends by itself, out at the end. */
    public float weight(double now) {
        if (now < start || over(now)) return 0;
        double blend = def.blend();
        if (blend <= 0) return 1;
        double w = Math.min(1, (now - start) / blend);
        if (!loop && !def.hold()) w = Math.min(w, (def.length() - total(now)) / speed / blend);
        return (float) smooth(Math.max(0, w));
    }

    public static double smooth(double x) {
        return x * x * (3 - 2 * x);
    }
}
