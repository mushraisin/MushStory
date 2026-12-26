package dev.mce.editor;

import dev.mce.data.model.Prop;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/** What an author would only notice in the game: a scene that is allowed, but does not do what it says (D125). */
final class Remarks {
    /**
     * @param track the key it is about, or -1 for the whole scene
     * @param what the last part of the translation key
     */
    record Remark(int time, int track, int key, String what, List<String> with) {}

    /** Letters somebody reads in a tick, and the time to notice that there is a line. */
    private static final double LETTERS = 1.25;

    private static final int NOTICE = 8;
    /** Blocks a tick that no legs run, how far a hand gets, and a move so short that it is a cut. */
    private static final double FAST = 0.5, ARM = 1.35;

    private static final int CUT = 2;

    private final SceneTimeline line;
    private final SceneDef scene;
    private final Function<String, String> words, names;
    /** Whether a place of the scene is inside a block. */
    private final Predicate<V3> solid;

    private final List<Remark> out = new ArrayList<>();

    private Remarks(
            SceneTimeline line, Function<String, String> words, Function<String, String> names, Predicate<V3> solid) {
        this.line = line;
        this.scene = line.definition();
        this.words = words;
        this.names = names;
        this.solid = solid;
    }

    /**
     * @param words the text of a key
     * @param names what somebody in the scene is called
     * @param placed whether a place is set in this world
     */
    static List<Remark> of(
            SceneTimeline line,
            Function<String, String> words,
            Function<String, String> names,
            Predicate<String> placed,
            Predicate<V3> solid) {
        Remarks r = new Remarks(line, words, names, solid);
        r.scene.anchor().filter(a -> !placed.test(a)).ifPresent(a -> r.add(0, -1, -1, "place", a));
        r.lines();
        r.jumps();
        for (int t = 0; t < r.scene.tracks().size(); t++)
            r.track(t, r.scene.tracks().get(t));
        r.out.sort(Comparator.comparingInt(Remark::time));
        return r.out;
    }

    private void add(int time, int track, int key, String what, String... with) {
        out.add(new Remark(time, track, key, what, List.of(with)));
    }

    private static String number(double n) {
        return String.format(java.util.Locale.ROOT, "%.1f", n);
    }

    private interface Each {
        void key(int track, int key, TrackKey k);
    }

    private void each(Each to) {
        for (int t = 0; t < scene.tracks().size(); t++) {
            List<TrackKey> keys = scene.tracks().get(t).keys();
            for (int k = 0; k < keys.size(); k++) to.key(t, k, keys.get(k));
        }
    }

    /** Lines nobody has written, and lines that are gone before they are read. */
    private void lines() {
        each((t, k, key) -> {
            if (!(key instanceof TrackKey.Subtitle s)) return;
            String said = words.apply(s.text()).strip();
            if (said.isEmpty() || said.equals("...")) {
                add(s.t(), t, k, "empty");
                return;
            }
            int seen = 0;
            for (int i = s.t(); i < Math.min(scene.duration(), s.t() + s.ticks()); i++)
                if (line.subtitle(i).filter(x -> x == s).isPresent()) seen++;
            if (seen < NOTICE + said.length() / LETTERS) add(s.t(), t, k, "short", number(seen / 20.0));
        });
    }

    /** Ways through the scene that go round for ever or leave something out. */
    private void jumps() {
        each((t, k, key) -> {
            if (!(key instanceof TrackKey.Jump j) || j.when().isPresent()) return;
            int to = line.extras().checkpoint(j.to()).orElse(-1);
            if (to < 0) return; // an error already
            boolean asked = line.extras().controls().stream().anyMatch(c -> c.t() >= to && c.t() <= j.t());
            if (to <= j.t() && !asked) add(j.t(), t, k, "round");
            if (to > j.t()) between(j.t(), to);
        });
    }

    /** The first thing that never happens because the scene jumps over it. */
    private void between(int from, int to) {
        int[] first = {-1, -1, to};
        boolean[] entered = {false};
        each((t, k, key) -> {
            if (key.t() <= from || key.t() >= to) return;
            if (key instanceof TrackKey.Checkpoint) entered[0] = true;
            else if (key.oneShot() && key.t() < first[2]) {
                first[0] = t;
                first[1] = k;
                first[2] = key.t();
            }
        });
        if (first[0] >= 0 && !entered[0]) add(first[2], first[0], first[1], "over");
    }

    private void track(int t, Track track) {
        String who = track.target().orElse("");
        TrackKey.Actor before = null;
        for (int k = 0; k < track.keys().size(); k++) {
            switch (track.keys().get(k)) {
                case TrackKey.Actor a -> {
                    if (before != null) speed(t, k, who, before, a);
                    boolean moved = before == null || !before.pos().equals(a.pos());
                    if (moved && a.with().isEmpty() && inside(a.pos())) add(a.t(), t, k, "inside", names.apply(who));
                    before = a;
                }
                case TrackKey.Camera c
                when c.shot().target().isEmpty() -> {
                    if (c.shot().pos().filter(solid).isPresent()) add(c.t(), t, k, "camera");
                }
                case TrackKey.Touch h -> reach(t, k, h);
                default -> {}
            }
        }
    }

    /** The legs may stand in grass or on a slab; the middle of the body and the eyes need room. */
    private boolean inside(V3 feet) {
        return solid.test(StepBody.up(feet, 0.9)) || solid.test(StepBody.up(feet, SceneTimeline.EYE));
    }

    private void speed(int t, int k, String who, TrackKey.Actor from, TrackKey.Actor to) {
        int ticks = to.t() - from.t();
        if (ticks <= CUT || !from.with().equals(to.with())) return;
        double fast = StepBody.flat(from.pos(), to.pos()) / ticks;
        if (fast > FAST) add(to.t(), t, k, "fast", names.apply(who), number(fast * 20));
    }

    /** A hand that never gets where it should while it is held out. */
    private void reach(int t, int k, TrackKey.Touch h) {
        double least = Double.MAX_VALUE;
        for (int i = h.t(); i <= h.t() + Math.max(h.ticks(), h.blend()); i += 2) {
            Optional<V3> hand = body(h.actor(), i), to = h.to().isPresent() ? body(h.to().get(), i) : h.pos();
            if (hand.isEmpty() || to.isEmpty()) return;
            boolean body =
                    h.to().isPresent() && scene.props().stream().map(Prop::id).noneMatch(h.to().get()::equals);
            double up =
                    body ? 0 : Math.max(0, Math.abs(to.get().y() - hand.get().y() - 1) - 0.4);
            least = Math.min(least, Math.hypot(StepBody.flat(hand.get(), to.get()), up));
        }
        if (least > ARM) add(h.t(), t, k, "far", names.apply(h.actor()), number(least));
    }

    private final Map<String, Optional<V3>> still = new HashMap<>();

    /** Where somebody or something is; nothing for whom the scene does not place. */
    private Optional<V3> body(String id, int time) {
        boolean thing = scene.props().stream().anyMatch(p -> p.id().equals(id));
        if (thing) return line.props().middle(id, time, line.props().rough());
        var pose = line.actor(id, time);
        if (pose.isPresent()) return Optional.of(pose.get().pos());
        return still.computeIfAbsent(
                id,
                x -> scene.actors().stream()
                        .filter(a -> a.id().equals(x))
                        .findFirst()
                        .flatMap(SceneDef.ActorBinding::spawn));
    }
}
