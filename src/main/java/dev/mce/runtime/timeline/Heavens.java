package dev.mce.runtime.timeline;

import dev.mce.data.model.Easing;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.SkyLook;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/** The sky of a scene and the other lands in it, at any moment (D186). */
public final class Heavens {
    /** The land that nobody has chosen, and how many blocks it is across. */
    public static final String LAND = "earth";

    public static final int SIZE = 160;
    /** Haze that nobody has set: the land is seen as far as always. */
    public static final double CLEAR = 2000;

    /**
     * @param much 0 the sky of the world, 1 only this one
     * @param turn where the bright place is, degrees to the right of straight ahead
     */
    public record Air(
            double much,
            int low,
            int middle,
            int high,
            int glow,
            int light,
            int cloud,
            double turn,
            double haze,
            double clouds,
            double stars) {}

    /** @param gap from the eye to its ground, counted in its own radius */
    public record Ball(
            String id,
            double gap,
            double turn,
            double up,
            double spin,
            double tilt,
            double sun,
            double crack,
            double mist,
            double tone,
            double lights,
            int air,
            String land,
            int size) {
        /** Half of how wide it is seen, as an angle. */
        public double wide() {
            return Math.asin(1 / (1 + gap));
        }
    }

    private final List<TrackKey.Sky> skies = new ArrayList<>();
    private final Map<String, List<TrackKey.Planet>> balls = new LinkedHashMap<>();

    Heavens(SceneDef def) {
        for (Track t : def.tracks()) {
            if (t.muted()) continue;
            for (TrackKey k : t.keys()) {
                if (k instanceof TrackKey.Sky s) skies.add(s);
                if (k instanceof TrackKey.Planet p)
                    balls.computeIfAbsent(t.target().orElse(""), x -> new ArrayList<>())
                            .add(p);
            }
        }
        skies.sort(Comparator.comparingInt(TrackKey::t));
        balls.values().forEach(l -> l.sort(Comparator.comparingInt(TrackKey::t)));
    }

    public boolean isEmpty() {
        return skies.isEmpty() && balls.isEmpty();
    }

    // --- the sky ---

    public Optional<Air> air(double time) {
        if (skies.isEmpty() || time < skies.getFirst().t()) return Optional.empty();
        int i = before(skies, time);
        TrackKey.Sky a = skies.get(i);
        if (i + 1 >= skies.size()) return some(air(a, a));
        TrackKey.Sky b = skies.get(i + 1);
        double e = way(a, b, a.ease(), time);
        // from the usual sky to another one only its strength grows: its colours are there at once
        Air x = air(a, a.look() == SkyLook.USUAL ? b : a), y = air(b, b.look() == SkyLook.USUAL ? a : b);
        return some(new Air(
                Eases.lerp(x.much, y.much, e),
                mix(x.low, y.low, e),
                mix(x.middle, y.middle, e),
                mix(x.high, y.high, e),
                mix(x.glow, y.glow, e),
                mix(x.light, y.light, e),
                mix(x.cloud, y.cloud, e),
                Eases.lerp(x.turn, y.turn, e),
                Math.exp(Eases.lerp(Math.log(x.haze), Math.log(y.haze), e)),
                Eases.lerp(x.clouds, y.clouds, e),
                Eases.lerp(x.stars, y.stars, e)));
    }

    private static Optional<Air> some(Air a) {
        return a.much > 0.001 ? Optional.of(a) : Optional.empty();
    }

    private static Air air(TrackKey.Sky k, TrackKey.Sky of) {
        SkyLook l = of.look();
        return new Air(
                k.look() == SkyLook.USUAL ? 0 : 1,
                of.low().orElse(l.low),
                of.middle().orElse(l.middle),
                of.high().orElse(l.high),
                of.glow().orElse(l.glow),
                of.light().orElse(l.light),
                l.cloud,
                of.turn().orElse(0.0),
                of.haze().orElse(CLEAR),
                of.clouds().orElse(0.4),
                of.stars().orElse(l.stars));
    }

    // --- the lands in it ---

    public List<Ball> balls(double time) {
        List<Ball> out = new ArrayList<>();
        balls.forEach((id, keys) -> ball(id, keys, time).ifPresent(out::add));
        out.sort(Comparator.comparingDouble(b -> -b.gap)); // the nearer one covers the other
        return out;
    }

    /** One of them also when it is hidden: the editor takes hold of it. */
    public Optional<Ball> ball(String id, double time) {
        return Optional.ofNullable(balls.get(id)).map(keys -> at(id, keys, time));
    }

    private static Optional<Ball> ball(String id, List<TrackKey.Planet> keys, double time) {
        if (time < keys.getFirst().t() || keys.get(before(keys, time)).hidden()) return Optional.empty();
        return Optional.of(at(id, keys, time));
    }

    private static Ball at(String id, List<TrackKey.Planet> keys, double time) {
        int i = before(keys, time);
        TrackKey.Planet a = keys.get(i), b = i + 1 < keys.size() ? keys.get(i + 1) : a;
        double e = way(a, b, a.ease().orElse(Easing.LINEAR), time);
        ToDoubleFunction<ToDoubleFunction<TrackKey.Planet>> mix = f -> a.ease().isPresent() || a == b
                ? Eases.lerp(f.applyAsDouble(a), f.applyAsDouble(b), e)
                : through(keys, i, e, f);
        int size = last(keys, i, TrackKey.Planet::size).orElse(SIZE);
        return new Ball(
                id,
                gap(mix.applyAsDouble(TrackKey.Planet::near), size),
                mix.applyAsDouble(TrackKey.Planet::turn),
                mix.applyAsDouble(TrackKey.Planet::up),
                mix.applyAsDouble(TrackKey.Planet::spin),
                mix.applyAsDouble(TrackKey.Planet::tilt),
                mix.applyAsDouble(TrackKey.Planet::sun),
                mix.applyAsDouble(TrackKey.Planet::crack),
                mix.applyAsDouble(TrackKey.Planet::mist),
                mix.applyAsDouble(TrackKey.Planet::tone),
                mix.applyAsDouble(TrackKey.Planet::lights),
                mix(a.air().orElse(0xBCD8FF), b.air().orElse(0xBCD8FF), e),
                last(keys, i, TrackKey.Planet::land).orElse(LAND),
                size);
    }

    /**
     * Evenly through all keys that have no easing of their own: never a jerk at a key, and never further than the two
     * keys beside it say.
     */
    private static double through(
            List<TrackKey.Planet> keys, int i, double u, ToDoubleFunction<TrackKey.Planet> f) {
        double from = f.applyAsDouble(keys.get(i)), to = f.applyAsDouble(keys.get(i + 1)), by = to - from;
        int ticks = keys.get(i + 1).t() - keys.get(i).t();
        double a = slope(keys, i, f) * ticks, b = slope(keys, i + 1, f) * ticks;
        double u2 = u * u, u3 = u2 * u;
        return from + by * (3 * u2 - 2 * u3) + a * (u3 - 2 * u2 + u) + b * (u3 - u2);
    }

    /** How fast something changes at a key, per tick; not at all at a turning point and where it begins and ends. */
    private static double slope(List<TrackKey.Planet> keys, int i, ToDoubleFunction<TrackKey.Planet> f) {
        if (i == 0 || i == keys.size() - 1 || keys.get(i - 1).ease().isPresent() || keys.get(i).ease().isPresent())
            return 0;
        double h0 = keys.get(i).t() - keys.get(i - 1).t(), h1 = keys.get(i + 1).t() - keys.get(i).t();
        if (h0 <= 0 || h1 <= 0) return 0;
        double at = f.applyAsDouble(keys.get(i));
        double d0 = (at - f.applyAsDouble(keys.get(i - 1))) / h0, d1 = (f.applyAsDouble(keys.get(i + 1)) - at) / h1;
        if (d0 * d1 <= 0) return 0;
        double w0 = 2 * h1 + h0, w1 = h1 + 2 * h0;
        return (w0 + w1) / (w0 / d0 + w1 / d1);
    }

    /** The nearest it comes: the houses on it are above the head. */
    private static final double LEAST = 22, FAR = 12;

    /** Every step nearer looks as large as the one before it. */
    public static double gap(double near, int size) {
        return FAR * Math.pow(LEAST * 2 / size / FAR, near);
    }

    public static double near(double gap, int size) {
        return Math.clamp(Math.log(gap / FAR) / Math.log(LEAST * 2 / size / FAR), 0, 1);
    }

    private static <T> Optional<T> last(
            List<TrackKey.Planet> keys, int upTo, Function<TrackKey.Planet, Optional<T>> what) {
        for (int i = upTo; i >= 0; i--) if (what.apply(keys.get(i)).isPresent()) return what.apply(keys.get(i));
        return Optional.empty();
    }

    // --- between two keys ---

    private static int before(List<? extends TrackKey> keys, double time) {
        int i = 0;
        while (i + 1 < keys.size() && keys.get(i + 1).t() <= time) i++;
        return i;
    }

    private static double way(TrackKey a, TrackKey b, Easing ease, double time) {
        return b.t() <= a.t() ? 0 : Eases.apply(ease, Map.of(), (time - a.t()) / (b.t() - a.t()));
    }

    private static int mix(int a, int b, double e) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8)
            out |= (int) Math.round(Eases.lerp(a >> shift & 255, b >> shift & 255, e)) << shift;
        return out;
    }
}
