package dev.mce.runtime.npc;

import dev.mce.data.model.Senses;

/** How sure one watcher is about one player, 0..1 (D31). Only numbers, so tests can play it out. */
final class Suspicion {
    enum State {
        CALM,
        /** Something is there: it stops and goes to look. */
        WARY,
        SPOTTED
    }

    /** From here on the watcher does something about it. */
    static final double WARY_FROM = 0.4;
    /** Steps alone make a watcher come and look, but never sure. */
    private static final double HEARD_AT_MOST = 0.75;

    /** What the watcher notices this tick. */
    record Clue(boolean seen, double distance, boolean crouched, boolean still, double light, double noise) {
        static final Clue NONE = new Clue(false, 0, false, true, 1, 0);
    }

    double level;
    State state = State.CALM;
    /** Ticks since the watcher noticed anything. */
    int lost;

    /** Goes on by one tick; true when the state changed. */
    boolean tick(Senses s, Clue c) {
        double gain = 0;
        if (c.seen && c.distance <= s.sight()) {
            double near = 1 - c.distance / Math.max(0.1, s.sight());
            gain = (0.4 + 1.6 * near)
                    / s.notice()
                    * (c.crouched ? 0.45 : 1)
                    * (c.still ? 0.7 : 1)
                    * (0.4 + 0.6 * c.light);
            if (c.distance < 1.8) gain = Math.max(gain, 0.2); // right before the nose nothing helps
        }
        double heard = c.noise > 0 && c.distance <= s.hearing() * c.noise ? 0.9 / s.notice() : 0;
        if (gain > 0) level = Math.min(1, level + gain);
        if (heard > 0 && level < HEARD_AT_MOST) level = Math.min(HEARD_AT_MOST, level + heard);
        if (gain > 0 || heard > 0) lost = 0;
        else if (++lost > 20) level = Math.max(0, level - 1.0 / s.forget());
        State next = state;
        if (level >= 1) next = State.SPOTTED;
        else if (level <= 0) next = State.CALM;
        else if (state == State.CALM && level >= WARY_FROM) next = State.WARY;
        boolean changed = next != state;
        state = next;
        return changed;
    }
}
