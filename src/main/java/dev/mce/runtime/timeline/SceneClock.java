package dev.mce.runtime.timeline;

import dev.mce.data.model.Control;
import dev.mce.data.model.TrackKey;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * The clock of one playing scene (D27). It runs at the speed the scene asks for, stops at a
 * control and then goes the way the players push it. Knows no world and no network, so every rule
 * of controls is tested without the game.
 */
public final class SceneClock {
    /** The scene reaches its speed softly, so a step on a key is not a jerk. */
    private static final double EASE = 0.3;

    /** One tick of the clock: the keys it went over, and how a control ended. */
    public record Step(List<SceneTimeline.Fired> fired, Optional<Ended> ended) {}

    /** @param input which key decided it, or -1 */
    public record Ended(int control, boolean success, int input, List<Control.Outcome> outcomes) {}

    private final SceneTimeline line;
    private final SceneExtras extras;
    private double time;
    private double rate = 1;
    /** Keys up to this tick have been fired; going back and forth fires nothing twice. */
    private int fired;
    /** Controls up to this moment are done. */
    private double passed = -1;

    /** Something else says where it is (D283); less than 0 when nothing does. */
    private double driven = -1;

    private int active = -1;
    private int spent;
    private int picked = -1;
    private double goal;
    private final Set<Integer> held = new HashSet<>();

    public SceneClock(SceneTimeline line) {
        this.line = line;
        this.extras = line.extras();
    }

    public double time() {
        return time;
    }

    public int tick() {
        return (int) Math.floor(time + 1e-6);
    }

    /** Scene ticks per game tick right now. */
    public double rate() {
        return rate;
    }

    public OptionalInt active() {
        return active < 0 ? OptionalInt.empty() : OptionalInt.of(active);
    }

    /** Game ticks left to react, or -1 without a limit. */
    public int left() {
        if (active < 0 || control().time() == 0) return -1;
        return Math.max(0, control().time() - spent);
    }

    public boolean finished() {
        return active < 0 && time >= line.duration();
    }

    /** The question or piece the player plays now. */
    public Optional<TrackKey.Control> waits() {
        return active < 0 ? Optional.empty() : Optional.of(control());
    }

    private TrackKey.Control control() {
        return extras.controls().get(active);
    }

    /** What is at the very start of the scene. */
    public List<SceneTimeline.Fired> begin() {
        enter(0);
        return line.crossed(-1, 0);
    }

    /** The same for an author who looks at it from {@code from}; also gives what was before it. */
    public List<SceneTimeline.Fired> begin(int from) {
        if (from <= 0) return begin();
        List<SceneTimeline.Fired> out = new ArrayList<>(line.crossed(-1, from - 1));
        out.addAll(jump(Math.min(from, line.duration())));
        return out;
    }

    /** A key of control {@code of} went down or up; {@code false} when it means nothing now. */
    public boolean input(int of, int key, boolean down) {
        if (active != of || key < 0 || key >= control().inputs().size()) return false;
        if (!down) return held.remove(key);
        held.add(key);
        TrackKey.Control c = control();
        if (c.mode() == Control.Mode.CHOOSE && picked < 0) picked = key;
        if (c.mode() == Control.Mode.MASH) {
            double step = Math.max(1, c.ticks()) / (double) c.presses();
            goal = Math.min(c.t() + c.ticks(), Math.max(goal, time) + step);
        }
        return true;
    }

    public void releaseAll() {
        held.clear();
    }

    /** From now on it is where it is told to be, and may go back. */
    public void drive(double to) {
        driven = Math.clamp(to, 0, line.duration());
    }

    public boolean driven() {
        return driven >= 0;
    }

    public Step advance() {
        if (driven >= 0) {
            rate = driven - time;
            time = passed = driven;
            return new Step(fire(), Optional.empty());
        }
        if (active < 0) {
            rate = approach(rate, extras.speed(time));
            enter(Math.min(line.duration(), time + rate));
            return new Step(fire(), Optional.empty());
        }
        TrackKey.Control c = control();
        spent++;
        double end = c.t() + c.ticks(), before = time;
        boolean done = false;
        switch (c.mode()) {
            case CHOOSE -> {
                rate = approach(rate, time >= end ? 0 : c.speed().orElse(c.ticks() > 0 ? 1f : 0f));
                time = Math.min(end, time + rate);
                done = picked >= 0;
            }
            case HOLD -> {
                int way = held.stream().anyMatch(k -> !c.inputs().get(k).back()) ? 1 : held.isEmpty() ? 0 : -1;
                rate = approach(rate, way * c.speed().orElse(1f) * extras.speed(time));
                time = Math.max(c.t(), Math.min(end, time + rate));
                done = time >= end;
            }
            case MASH -> {
                if (goal > time) time = Math.min(goal, time + Math.max(0.5, (goal - time) * 0.35));
                else time = goal = Math.max(c.t(), time - c.slip());
                rate = time - before;
                done = time >= end;
            }
        }
        if (time == before) rate = 0;
        List<SceneTimeline.Fired> keys = fire();
        boolean late = !done && c.time() > 0 && spent >= c.time();
        if (!done && !late) return new Step(keys, Optional.empty());
        List<Control.Outcome> out = new ArrayList<>();
        if (late) out.add(c.miss());
        else {
            if (picked >= 0) out.add(c.inputs().get(picked).then());
            out.add(c.then());
        }
        out.removeIf(Control.Outcome::nothing);
        Ended ended = new Ended(active, done, picked, out);
        leave();
        return new Step(keys, Optional.of(ended));
    }

    private void leave() {
        active = -1;
        passed = time;
        held.clear();
        rate = Math.max(rate, 0.3); // pick up from where it stood
    }

    private void enter(double next) {
        OptionalInt hit = extras.controlIn(passed, next);
        if (hit.isEmpty()) {
            time = next;
            passed = next;
            return;
        }
        active = hit.getAsInt();
        time = goal = control().t();
        spent = 0;
        if (control().mode() != Control.Mode.CHOOSE) rate = 0;
        picked = -1;
        held.clear();
    }

    private List<SceneTimeline.Fired> fire() {
        int now = tick();
        if (now <= fired) return List.of();
        List<SceneTimeline.Fired> out = line.crossed(fired, now);
        fired = now;
        return out;
    }

    /** Goes to a checkpoint; the keys between are passed over, the ones at it fire. */
    public List<SceneTimeline.Fired> jump(int to) {
        active = -1;
        held.clear();
        passed = to - 0.001;
        fired = to - 1;
        rate = Math.max(rate, 0.3);
        enter(to);
        return fire();
    }

    /**
     * Skipping: runs on to the next control or the end and gives the keys on the way that still
     * have to count. The caller leaves out what is only seen or heard.
     */
    public List<SceneTimeline.Fired> fastForward() {
        active = -1;
        held.clear();
        enter(line.duration());
        return fire();
    }

    /** The same, but only up to a moment (D189). */
    public List<SceneTimeline.Fired> forward(int to) {
        if (active >= 0) return List.of();
        enter(Math.min(line.duration(), to));
        return fire();
    }

    /** As if nothing had been played. */
    public void restart() {
        time = 0;
        rate = 1;
        fired = 0;
        passed = -1;
        active = -1;
        held.clear();
    }

    private static double approach(double from, double to) {
        return Math.abs(to - from) < 0.02 ? to : from + (to - from) * EASE;
    }
}
