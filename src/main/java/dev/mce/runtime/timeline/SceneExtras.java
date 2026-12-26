package dev.mce.runtime.timeline;

import dev.mce.data.model.SceneDef;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.anim.PoseLayer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/** The parts of a scene about its clock, the player's hand in it and the look of the picture (D27). */
public final class SceneExtras {
    private final List<TrackKey.Control> controls = new ArrayList<>();
    private final List<TrackKey.Look> looks = new ArrayList<>();
    private final List<TrackKey.Speed> speeds = new ArrayList<>();
    private final List<TrackKey.Filter> filters = new ArrayList<>();
    private final List<TrackKey.Blur> blurs = new ArrayList<>();
    private final List<TrackKey.Effect> effects = new ArrayList<>();
    private final Map<String, List<PoseLayer>> poses = new HashMap<>();
    private final Map<String, Integer> checkpoints = new HashMap<>();

    /** The other sky over it, and the lands in that sky. */
    public final Heavens heavens;

    /** The scene itself. */
    public final SceneDef def;

    SceneExtras(SceneDef def) {
        this.def = def;
        this.heavens = new Heavens(def);
        for (Track track : def.tracks()) {
            if (track.type() == Track.Type.POSE && !track.muted())
                poses.computeIfAbsent(track.target().orElse(""), k -> new ArrayList<>())
                        .add(new PoseLayer(track));
            if (track.muted() || track.type() != Track.Type.EVENT) continue;
            for (TrackKey key : track.keys()) {
                if (key instanceof TrackKey.Control c) controls.add(c);
                if (key instanceof TrackKey.Look l) looks.add(l);
                if (key instanceof TrackKey.Speed s) speeds.add(s);
                if (key instanceof TrackKey.Filter f) filters.add(f);
                if (key instanceof TrackKey.Blur b) blurs.add(b);
                if (key instanceof TrackKey.Effect e) effects.add(e);
                if (key instanceof TrackKey.Checkpoint c) checkpoints.putIfAbsent(c.name(), c.t());
            }
        }
        controls.sort(Comparator.comparingInt(TrackKey::t));
    }

    /** The poses set for somebody in the scene itself, one layer for each track (D43). */
    public List<PoseLayer> poses(String who) {
        return poses.getOrDefault(who, List.of());
    }

    /** In the order of time; both sides of the network count them the same way. */
    public List<TrackKey.Control> controls() {
        return controls;
    }

    /** The first control whose moment is in {@code (after, upTo]}. */
    public OptionalInt controlIn(double after, double upTo) {
        for (int i = 0; i < controls.size(); i++) {
            int t = controls.get(i).t();
            if (t > after && t <= upTo) return OptionalInt.of(i);
        }
        return OptionalInt.empty();
    }

    /** A moment that is not in the middle of a piece the player plays: then it is the beginning of the piece. */
    public int outside(int at) {
        for (TrackKey.Control c : controls) if (at > c.t() && at < c.t() + c.ticks()) return c.t();
        return at;
    }

    /** Where a jump lands: a checkpoint. */
    public OptionalInt checkpoint(String name) {
        Integer t = checkpoints.get(name);
        return t == null ? OptionalInt.empty() : OptionalInt.of(t);
    }

    /** How fast the clock of the scene goes: 1, or a slow motion. */
    public double speed(double time) {
        double out = 1;
        for (TrackKey.Speed s : speeds) {
            double w = weight(time, s.t(), s.ticks(), s.blend());
            if (w > 0) out = out + (s.speed() - out) * w;
        }
        return out;
    }

    /** A moment the player may look around, and how far it is faded in. */
    public record Looking(TrackKey.Look look, double weight) {}

    public List<TrackKey.Effect> effects() {
        return effects;
    }

    public Optional<Looking> look(double time) {
        for (TrackKey.Look l : looks) {
            if (time < l.t() || time >= l.t() + l.ticks()) continue;
            return Optional.of(new Looking(l, Math.min(1, (l.t() + l.ticks() - time) / 8)));
        }
        return Optional.empty();
    }

    /** All looks of the picture now: two that meet change into each other. */
    public List<PictureLayer> filters(double time) {
        List<PictureLayer> out = new ArrayList<>();
        for (TrackKey.Filter f : filters) {
            double w = weight(time, f.t(), f.ticks(), f.blend());
            if (w <= 0) continue;
            double way = (time - f.t()) / f.ticks();
            double power = f.power() + (f.to().orElse(f.power()) - f.power()) * way;
            out.add(new PictureLayer(f.look(), w * power, f.color().orElse(PictureLayer.WHITE)));
        }
        return PictureLayer.together(out);
    }

    public record Blurred(TrackKey.Blur blur, double weight) {}

    public Optional<Blurred> blur(double time) {
        Blurred best = null;
        for (TrackKey.Blur b : blurs) {
            double w = weight(time, b.t(), b.ticks(), b.blend()) * b.power();
            if (w > 0 && (best == null || w >= best.weight)) best = new Blurred(b, w);
        }
        return Optional.ofNullable(best);
    }

    private static double weight(double time, int t, int ticks, int blend) {
        double e = time - t, left = ticks - e;
        if (e < 0 || left <= 0) return 0;
        if (blend == 0) return 1;
        double u = Math.min(1, Math.min(e, left) / blend);
        return u * u * (3 - 2 * u);
    }
}
