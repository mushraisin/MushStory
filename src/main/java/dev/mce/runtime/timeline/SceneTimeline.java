package dev.mce.runtime.timeline;

import dev.mce.data.model.SceneDef;
import dev.mce.data.model.Target;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;
import net.minecraft.resources.ResourceLocation;

/**
 * Pure evaluation of a scene at a time (ARCHITECTURE §5): the same inputs give the same camera on
 * every machine and after any seek. Built once per started scene; immutable.
 */
public final class SceneTimeline {
    public static final double EYE = 1.62;
    /** How high the eyes of an actor are; whoever draws the scene knows the 3D models. */
    public ToDoubleFunction<String> eyes = id -> EYE;

    /** The viewer as a track target: can be moved and animated like an actor (D23). */
    public static final String PLAYER = "player";

    private static final double LOOK_TICKS = 10;
    static final float SHAKE_DEGREES = 4f;
    private static final V3 ZERO = new V3(0, 0, 0);

    /** A key with the track it came from (anim keys need the track target). */
    public record Fired(Track.Type type, Optional<String> target, TrackKey key) {}

    private final SceneDef def;
    private final Map<String, List<Double>> curves;
    private final Map<String, V3> places;
    private final List<TrackKey.Subtitle> subtitles = new ArrayList<>();
    private final List<TrackKey.Text> texts = new ArrayList<>();
    private final List<TrackKey.Fade> fades = new ArrayList<>();
    private final List<TrackKey.Flash> flashes = new ArrayList<>();
    private final List<TrackKey.Shake> shakes = new ArrayList<>();
    private final List<TrackKey.Hold> holds = new ArrayList<>();
    private final List<TrackKey.Touch> touches = new ArrayList<>();
    private final Map<String, ActorPath> paths = new HashMap<>();
    private final SceneProps props;
    private final CameraPath camera;
    private final SceneExtras extras;
    private final List<Fired> fired = new ArrayList<>();

    public SceneTimeline(SceneDef def, Map<String, List<Double>> curves) {
        this(def, curves, Map.of());
    }

    /** {@code places}: other places the scene points at, see {@link ScenePlaces}. */
    public SceneTimeline(SceneDef def, Map<String, List<Double>> curves, Map<String, V3> places) {
        this.def = def;
        this.extras = new SceneExtras(def);
        this.places = Map.copyOf(places);
        this.curves = Map.copyOf(curves);
        List<TrackKey.Camera> shots = new ArrayList<>();
        Map<String, List<TrackKey.Actor>> actors = new HashMap<>();
        Map<String, List<TrackKey.Prop>> things = new HashMap<>();
        for (Track track : def.tracks()) {
            if (track.muted()) continue;
            for (TrackKey key : track.keys()) {
                switch (key) {
                    case TrackKey.Camera c -> shots.add(c);
                    case TrackKey.Actor a ->
                        actors.computeIfAbsent(track.target().orElse(""), k -> new ArrayList<>())
                                .add(a);
                    case TrackKey.Prop p ->
                        things.computeIfAbsent(track.target().orElse(""), k -> new ArrayList<>())
                                .add(p);
                    case TrackKey.Subtitle s -> subtitles.add(s);
                    case TrackKey.Text s -> texts.add(s);
                    case TrackKey.Pose p -> {} // kept in the extras
                    default -> {
                        if (key instanceof TrackKey.Fade f) fades.add(f);
                        if (key instanceof TrackKey.Flash f) flashes.add(f);
                        if (key instanceof TrackKey.Shake s) shakes.add(s);
                        if (key instanceof TrackKey.Hold h) holds.add(h);
                        if (key instanceof TrackKey.Touch t) touches.add(t);
                        fired.add(new Fired(track.type(), track.target(), key));
                    }
                }
            }
        }
        // stable sort keeps file order for equal t (DATA_FORMAT §7)
        fired.sort(Comparator.comparingInt(f -> f.key().t()));
        holds.sort(Comparator.comparingInt(TrackKey::t));
        shots.sort(Comparator.comparingInt(TrackKey::t));
        camera = new CameraPath(shots, this.curves, def.perspective());
        actors.forEach((id, keys) -> {
            if (keys.isEmpty()) return;
            keys.sort(Comparator.comparingInt(TrackKey::t));
            paths.put(id, new ActorPath(keys, this.curves));
        });
        props = new SceneProps(def, things, this.curves, this::actor);
    }

    public SceneDef definition() {
        return def;
    }

    public Map<String, V3> places() {
        return places;
    }

    public int duration() {
        return def.duration();
    }

    /** Controls, slow motion and filters. */
    public SceneExtras extras() {
        return extras;
    }

    public boolean hasCamera() {
        return !camera.empty();
    }

    /** The viewer does something in this scene, even if the camera stays theirs. */
    public boolean viewerActs() {
        return !animations(PLAYER, duration()).isEmpty()
                || !extras.poses(PLAYER).isEmpty()
                || touches().stream()
                        .anyMatch(k -> k.actor().equals(PLAYER)
                                || k.mutual() && k.to().filter(PLAYER::equals).isPresent());
    }

    /** The things of the scene. */
    public SceneProps props() {
        return props;
    }

    // --- camera ---

    /** Where somebody's eyes are and look; only the client knows, it needs their body. */
    public interface Eyes {
        Pose of(String who, double time);
    }

    /** What the shot at {@code time} looks at, if it follows something. */
    public Optional<Target> cameraTarget(double time) {
        return camera.target(time);
    }

    /** Whose eyes the shot at {@code time} looks through, if anybody's. */
    public Optional<String> throughEyes(double time) {
        return camera.throughEyes(time);
    }

    public Optional<Pose> camera(double time, TargetResolver targets, Eyes eyes) {
        return camera.at(time, targets, eyes);
    }

    public Optional<Pose> camera(double time, TargetResolver targets) {
        return camera.at(time, targets, null);
    }

    /** Pitch and yaw (scene space) to look from {@code from} at {@code to}. */
    public static float[] lookAt(V3 from, V3 to) {
        double dx = to.x() - from.x(), dy = to.y() - from.y(), dz = to.z() - from.z();
        double flat = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, flat));
        return new float[] {pitch, yaw};
    }

    // --- actors ---

    /** Where an actor stands and faces; before the first key, the first key holds. */
    public Optional<Pose> actor(String id, double time) {
        return actor(id, time, 0);
    }

    /** The same counted from whom the actor goes along with, as it is written in the keys. */
    public Optional<Pose> own(String id, double time) {
        return Optional.ofNullable(paths.get(id)).map(p -> p.pose(time));
    }

    /** Whom or what an actor goes along with at a moment. */
    public Optional<Pose> leader(String id, double time) {
        return Optional.ofNullable(paths.get(id)).flatMap(p -> leader(p, time, 0));
    }

    private Optional<Pose> leader(ActorPath path, double time, int depth) {
        return depth > 4
                ? Optional.empty()
                : path.with(time).flatMap(w -> actor(w, time, depth + 1).or(() -> props.stance(w, time)));
    }

    private Optional<Pose> actor(String id, double time, int depth) {
        ActorPath path = paths.get(id);
        if (path == null) return Optional.empty();
        Pose own = path.pose(time);
        Optional<Pose> leader = leader(path, time, depth);
        if (leader.isEmpty()) return Optional.of(own);
        Pose l = leader.get();
        double a = Math.toRadians(l.yaw()), c = Math.cos(a), n = Math.sin(a);
        V3 p = own.pos();
        V3 at = new V3(
                l.pos().x() + p.x() * c - p.z() * n,
                l.pos().y() + p.y(),
                l.pos().z() + p.x() * n + p.z() * c);
        return Optional.of(new Pose(at, own.pitch(), l.yaw() + own.yaw(), 0, 0, own.perspective()));
    }

    /** How a body walks right now. */
    public record Walk(double distance, double speed, Optional<ResourceLocation> gait) {}

    /** Somebody who goes along with another walks as they do. */
    public Optional<Walk> walk(String id, double time) {
        ActorPath path = paths.get(id);
        if (path == null) return Optional.empty();
        ActorPath.Walk w = path.walk(time);
        ActorPath leader = path.with(time).map(paths::get).orElse(null);
        if (leader == null || leader == path) return Optional.of(new Walk(w.distance(), w.speed(), w.gait()));
        ActorPath.Walk l = leader.walk(time);
        return Optional.of(new Walk(l.distance(), l.speed(), w.gait().or(l::gait)));
    }

    /** Pitch and yaw of an actor's head: where it looks, or straight ahead; eases between targets. */
    public float[] head(String id, Pose body, double time, TargetResolver targets) {
        float[] now = {body.pitch(), body.yaw()};
        float[] before = now;
        double since = LOOK_TICKS;
        for (TrackKey.Actor k : paths.containsKey(id) ? paths.get(id).keys : List.<TrackKey.Actor>of()) {
            if (k.t() > time) break;
            V3 eye = new V3(
                    body.pos().x(),
                    body.pos().y() + eyes.applyAsDouble(id),
                    body.pos().z());
            before = now;
            now = k.lookAt()
                    .filter(t -> !(t instanceof Target.Actor a && props.with(a.name(), time, id))) // in the own hand
                    .flatMap(t -> targets.resolve(t, time))
                    .map(t -> lookAt(eye, t))
                    .orElse(new float[] {body.pitch(), body.yaw()});
            since = k.t() == 0 ? LOOK_TICKS : time - k.t();
        }
        double u = Math.min(1, since / LOOK_TICKS);
        u = u * u * (3 - 2 * u);
        return new float[] {Eases.lerpAngle(before[0], now[0], u), Eases.lerpAngle(before[1], now[1], u)};
    }

    /**
     * The animation keys of an actor or the player up to {@code time}, oldest first, one list for
     * each of its tracks: later tracks lie over the earlier ones (D25).
     */
    public List<List<TrackKey.Anim>> animations(String id, double time) {
        return def.tracks().stream()
                .filter(t -> t.type() == Track.Type.ANIM
                        && !t.muted()
                        && t.target().filter(id::equals).isPresent())
                .map(t -> t.keys().stream()
                        .map(TrackKey.Anim.class::cast)
                        .filter(k -> k.t() <= time)
                        .toList())
                .filter(l -> !l.isEmpty())
                .toList();
    }

    /** What the scene put into a hand, or empty when it said nothing about it. */
    public Optional<ResourceLocation> held(String id, boolean off, double time) {
        ResourceLocation item = null;
        for (TrackKey.Hold h : holds)
            if (h.t() <= time && h.off() == off && h.actor().equals(id)) item = h.item();
        return Optional.ofNullable(item);
    }

    /** All touches of the scene. */
    public List<TrackKey.Touch> touches() {
        return touches;
    }

    /** A touch going on now and how far the hand is on its way, 0..1. */
    public record Touching(TrackKey.Touch touch, float weight) {}

    public List<Touching> touches(double time) {
        List<Touching> out = new ArrayList<>();
        for (TrackKey.Touch k : touches) {
            double e = time - k.t(), left = k.ticks() - e;
            if (e < 0 || left <= 0) continue;
            double w = k.blend() == 0 ? 1 : Math.min(1, Math.min(e, left) / k.blend());
            out.add(new Touching(k, (float) (w * w * (3 - 2 * w))));
        }
        return out;
    }

    /** Default resolver: actors from their tracks or spawn points, anchors from {@link #places()}, the player via {@code player}. */
    public TargetResolver resolver(DoubleFunction<Optional<V3>> player) {
        return (target, time) -> switch (target) {
            case Target.Player p ->
                actor(PLAYER, time)
                        .map(a -> new V3(a.pos().x(), a.pos().y() + EYE, a.pos().z()))
                        .or(() -> player.apply(time));
            case Target.Pos p -> Optional.of(p.pos());
            case Target.Anchor a -> {
                V3 p = places.getOrDefault(a.name(), ZERO);
                yield Optional.of(new V3(p.x(), p.y() + EYE, p.z()));
            }
            case Target.Actor a ->
                actor(a.name(), time)
                        .map(Pose::pos)
                        .or(() -> def.actors().stream()
                                .filter(b -> b.id().equals(a.name()))
                                .findFirst()
                                .flatMap(SceneDef.ActorBinding::spawn))
                        .map(p -> new V3(p.x(), p.y() + eyes.applyAsDouble(a.name()), p.z()))
                        .or(() -> props.middle(a.name(), time));
        };
    }

    // --- overlays ---

    public Optional<TrackKey.Subtitle> subtitle(double time) {
        TrackKey.Subtitle shown = null;
        for (TrackKey.Subtitle s : subtitles) {
            if (s.t() <= time && time < s.t() + s.ticks()) shown = s;
        }
        return Optional.ofNullable(shown);
    }

    /** Free words that are on the screen, the last ones on top. */
    public List<TrackKey.Text> texts(double time) {
        return texts.stream().filter(s -> s.t() <= time && time < s.t() + s.ticks()).toList();
    }

    /** Full-screen colour overlay (fade or flash) as ARGB; alpha 0 when nothing is active. */
    public int overlay(double time) {
        double best = 0;
        int color = 0;
        for (TrackKey.Fade f : fades) {
            double e = time - f.t();
            if (e < 0) continue;
            double a;
            if (e < f.in()) a = e / f.in();
            else if (e < f.in() + f.hold()) a = 1;
            else if (f.out() > 0 && e < f.in() + f.hold() + f.out()) a = 1 - (e - f.in() - f.hold()) / f.out();
            else a = 0;
            if (a >= best) {
                best = a;
                color = f.color();
            }
        }
        for (TrackKey.Flash f : flashes) {
            double e = time - f.t();
            if (e < 0 || e >= f.ticks()) continue;
            double a = 1 - e / f.ticks();
            if (a >= best) {
                best = a;
                color = f.color();
            }
        }
        int alpha = (int) Math.round(Math.max(0, Math.min(1, best)) * 255);
        return alpha << 24 | (color & 0xFFFFFF);
    }

    /** Camera shake as {pitch, yaw, roll} offsets in degrees; deterministic for (seed, time). */
    public float[] shake(double time, long seed) {
        float p = 0, y = 0, r = 0;
        for (int i = 0; i < shakes.size(); i++) {
            TrackKey.Shake s = shakes.get(i);
            double e = time - s.t();
            if (e < 0 || e >= s.ticks()) continue;
            double amp = s.power() * (1 - e / s.ticks()) * SHAKE_DEGREES;
            long k = seed * 31 + i;
            p += (float) (amp * noise(k, time));
            y += (float) (amp * noise(k + 7, time));
            r += (float) (amp * 0.5 * noise(k + 13, time));
        }
        return new float[] {p, y, r};
    }

    static double noise(long key, double x) {
        double p1 = (key * 0x9E3779B97F4A7C15L >>> 40) / (double) (1L << 24) * Math.PI * 2;
        double p2 = (key * 0xC2B2AE3D27D4EB4FL >>> 40) / (double) (1L << 24) * Math.PI * 2;
        return Math.sin(x * 1.9 + p1) * 0.6 + Math.sin(x * 3.7 + p2) * 0.4;
    }

    // --- discrete keys ---

    /** Keys whose time is in {@code (from, to]}, in timeline order (one-shots fire, state keys apply). */
    public List<Fired> crossed(int from, int to) {
        List<Fired> out = new ArrayList<>();
        for (Fired f : fired) {
            int t = f.key().t();
            if (t > to) break;
            if (t > from) out.add(f);
        }
        return out;
    }

    /** State keys up to {@code tick} (inclusive), for seeking: one-shots are skipped. */
    public List<Fired> stateUpTo(int tick) {
        List<Fired> out = new ArrayList<>();
        for (Fired f : fired) {
            if (f.key().t() > tick) break;
            if (!f.key().oneShot()) out.add(f);
        }
        return out;
    }
}
