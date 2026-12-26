package dev.mce.runtime.dialogue;

import dev.mce.data.model.Gesture;

/** What somebody says with their head, read from how it turns (D123). Angles in degrees, one call a tick. */
public final class HeadMoves {
    /** A swing up or down, or to a side; so many of them one after another; the longest way between two. */
    private static final float PITCH = 4.5f, YAW = 7;

    public static final int SWINGS = 3;
    private static final int WINDOW = 14;

    /** So far from the one who asks, and so long, is looking away. */
    private static final float AWAY = 48;

    private static final int HOLD = 26;

    /** One axis: which way it goes, from where it turned. */
    private static final class Axis {
        final float least;
        float from, far, path;
        int way, swings, still;

        Axis(float least) {
            this.least = least;
        }

        void tick(float v) {
            path = path * 0.9f + Math.abs(v - last);
            last = v;
            if (way != 0 && (v - far) * way > 0) far = v;
            if (++still > WINDOW) {
                way = swings = 0;
                from = v;
                still = 0;
            }
            if (way == 0) {
                if (Math.abs(v - from) < least) return;
                way = v > from ? 1 : -1;
            } else {
                if ((far - v) * way < least) return;
                way = -way;
            }
            far = v;
            swings++;
            still = 0;
        }

        float last;
    }

    private final Axis pitch = new Axis(PITCH), yaw = new Axis(YAW);
    private float turned;
    private boolean begun;
    private int away;

    /**
     * @param toward where the one who asks is, NaN when nobody is
     */
    public void tick(float yRot, float xRot, float toward) {
        turned = begun ? turned + wrap(yRot - turned) : yRot; // goes on beyond 180
        if (!begun) {
            pitch.from = pitch.last = xRot;
            yaw.from = yaw.last = turned;
            begun = true;
        }
        pitch.tick(xRot);
        yaw.tick(turned);
        boolean off = !Float.isNaN(toward) && Math.abs(wrap(yRot - toward)) > AWAY;
        away = off ? away + 1 : Math.max(0, away - 3);
    }

    /** 0..1, how much of it was seen. */
    public float part(Gesture g) {
        return switch (g) {
            case NOD -> part(pitch, yaw);
            case SHAKE -> part(yaw, pitch);
            case AWAY -> Math.min(1, away / (float) HOLD);
            case SILENT -> 0;
        };
    }

    private static float part(Axis a, Axis other) {
        if (a.path < other.path * 1.3f) return 0; // aslant is neither yes nor no
        return Math.min(1, a.swings / (float) SWINGS);
    }

    private static float wrap(float d) {
        return d - 360 * Math.round(d / 360);
    }
}
