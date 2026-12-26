package dev.mce.client.scene;

import dev.mce.client.ui.VoteSign;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Client copy of one playing scene: the timeline plus a local clock re-anchored by the server.
 * Between two words of the server it runs on at the last known speed (D27).
 */
final class ScenePlayback {
    /** Further off than this the picture jumps instead of catching up. */
    private static final double FAR = 4;

    final int instance;
    final String sceneId;
    final SceneTimeline timeline;
    final AnchorFrame frame;
    final long seed;
    final boolean skippable;
    final Map<String, ScenePayloads.Speaker> speakers;
    /** The editor looks at the posed bodies through this. */
    Consumer<Map<String, Touches.Body>> watch = b -> {};
    /** The answer the editor works on, shown as if pointed at; -1 for none. */
    int pointed = -1;
    /** The editor looks from here and not through the camera of the scene; else null. */
    Supplier<Pose> from;

    private double now;
    private double rate = 1;
    int tick;
    private int heard;
    /** A talk in it is on, or an author has stopped it. */
    boolean paused, held;
    /** The control that waits for the player, or -1. */
    int control = -1;
    /** Game ticks left for it, or -1. */
    int left = -1;
    /** The control that ended last, how, and how long ago; for a short answer on screen. */
    int ended = -1;

    int result;
    int endedAge;
    /** Ticks since start on this client; drives the letterbox slide-in. */
    int age;
    /** Ticks since the server stopped it; the letterbox slides out, then the playback is dropped. */
    int closing = -1;

    ScenePlayback(
            int instance,
            String sceneId,
            SceneTimeline timeline,
            AnchorFrame frame,
            long seed,
            boolean skippable,
            Map<String, ScenePayloads.Speaker> speakers,
            int tick) {
        this.instance = instance;
        this.sceneId = sceneId;
        this.timeline = timeline;
        this.frame = frame;
        this.seed = seed;
        this.skippable = skippable;
        this.speakers = speakers;
        this.tick = tick;
        this.now = tick;
        this.heard = tick;
    }

    double time(float partial) {
        return paused || closing >= 0 ? now : limit(now + rate * partial);
    }

    /** The clock never runs past a control on its own, nor out of the piece a control covers. */
    private double limit(double to) {
        if (instance < 0) return Math.min(timeline.duration(), to); // a preview runs through
        if (control >= 0) {
            TrackKey.Control c = timeline.extras().controls().get(control);
            return Math.max(c.t(), Math.min(c.t() + c.ticks(), to));
        }
        var next = timeline.extras().controlIn(now, to);
        if (next.isPresent())
            to = timeline.extras().controls().get(next.getAsInt()).t();
        return Math.min(timeline.duration(), to);
    }

    /** One game tick on; gives the keys the clock went over for the first time. */
    List<SceneTimeline.Fired> advance() {
        if (instance < 0) rate = timeline.extras().speed(now);
        now = limit(now + rate);
        tick = (int) Math.floor(now + 1e-6);
        if (left > 0) left--;
        if (vote != null) vote.tick();
        if (ended >= 0 && ++endedAge > 12) ended = -1;
        if (tick <= heard) return List.of();
        List<SceneTimeline.Fired> out = timeline.crossed(heard, tick);
        heard = tick;
        return out;
    }

    /** Answers that are not for this player now, a bit for each. */
    private int closed;

    boolean closed(int answer) {
        return (closed >> answer & 1) != 0;
    }

    /** What they vote on now (D204), or null. */
    VoteSign vote;

    void sync(ScenePayloads.Clock p) {
        if (p.control() != control) vote = null;
        held = p.held();
        paused = p.paused() || held;
        rate = p.rate();
        left = p.left();
        if (p.result() != ScenePayloads.Clock.GOING && control >= 0) {
            ended = control;
            result = p.result();
            endedAge = 0;
        }
        control = p.control();
        closed = p.closed();
        double off = p.time() - now;
        if (p.jump() || Math.abs(off) > FAR) {
            now = p.time();
            heard = (int) Math.floor(now) - 1;
        } else {
            now += off * 0.4;
        }
        tick = (int) Math.floor(now + 1e-6);
    }

    /** How much of the piece a control covers is done, 0..1. */
    float progress(TrackKey.Control c, float partial) {
        return c.ticks() == 0 ? 0 : (float) ((time(partial) - c.t()) / c.ticks());
    }

    String describe() {
        return "scene " + sceneId + " #" + instance + " tick " + tick + " paused " + paused + " control " + control
                + " closing " + (closing >= 0);
    }

    /** There is a camera to look through. */
    /** It happens around the player, who goes on as before (D200). */
    boolean live;

    boolean films() {
        return from != null || !live && timeline.hasCamera();
    }

    void shows(dev.mce.client.ScenePreviewEvent.Shot s) {
        watch = s.watch();
        pointed = s.pointed();
        from = s.from();
    }

    Optional<TrackKey.Control> waiting() {
        if (instance < 0) { // the editor: the cursor already works while the mark is at such a choice
            return timeline.extras().controls().stream()
                    .filter(c -> c.cursor() && now >= c.t() && now <= c.t() + Math.max(8, c.ticks()))
                    .findFirst();
        }
        return control < 0
                ? Optional.empty()
                : Optional.of(timeline.extras().controls().get(control));
    }
}
