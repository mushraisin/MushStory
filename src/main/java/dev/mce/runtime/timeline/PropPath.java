package dev.mce.runtime.timeline;

import dev.mce.data.model.Contact;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Prop;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The way of one thing through a scene (D35). Each key is a place counted from what the thing is tied
 * to at that key: a hand, a block, another thing or nothing. Between two ties it goes from one to the
 * other wherever both are at that moment, so a thing flies into a hand that itself moves.
 */
public final class PropPath {
    /** Where the things that props are tied to are; only the client knows the hands of posed bodies. */
    public interface Ties {
        /** A character, at a spot of the body or at the feet. */
        Optional<Place> body(String who, Optional<Contact> at, double time);

        /** The middle of the top of a block. */
        V3 top(V3 block);
    }

    /**
     * @param origin where children and hands find it
     * @param light as bright and coloured as it is at this moment
     * @param held 0 free, 1 in a hand, where an item sits the way held items do
     * @param apart how far a piece of the world has gone to pieces, 0 to 1
     */
    public record Seen(
            Place origin, V3 scale, float held, boolean left, boolean visible, Optional<Lamp> light, double apart) {}

    private final Prop prop;
    private final List<TrackKey.Prop> keys;
    private final Map<String, List<Double>> curves;
    /** The light at each key; empty for a thing that does not shine. */
    private final List<Lamp> lights;

    PropPath(Prop prop, List<TrackKey.Prop> keys, Map<String, List<Double>> curves) {
        this.prop = prop;
        this.keys = List.copyOf(keys);
        this.curves = curves;
        lights = prop.light().map(this::lights).orElse(List.of());
    }

    private List<Lamp> lights(Lamp first) {
        List<Lamp> out = new ArrayList<>();
        Lamp now = first;
        for (TrackKey.Prop k : keys) {
            now = now.with(k.power().orElse(now.power()), k.color().orElse(now.color()));
            out.add(now);
        }
        return out;
    }

    private Optional<Lamp> light(int i, double e) {
        if (lights.isEmpty()) return Optional.empty();
        Lamp a = lights.get(i);
        if (e <= 0 || i + 1 >= lights.size()) return Optional.of(a);
        Lamp b = lights.get(i + 1);
        double u = Math.clamp(e, 0, 1);
        int color = 0;
        for (int shift = 16; shift >= 0; shift -= 8)
            color |= (int) Math.round(Eases.lerp(a.color() >> shift & 255, b.color() >> shift & 255, u)) << shift;
        return Optional.of(a.with(Math.max(0, Eases.lerp(a.power(), b.power(), u)), color));
    }

    Seen at(double time, java.util.function.Function<TrackKey.Prop, Place> tie) {
        int i = before(time);
        TrackKey.Prop a = keys.get(i);
        boolean shown = !a.hidden();
        if (i + 1 >= keys.size() || time <= a.t())
            return new Seen(
                    tie.apply(a).then(around(a.pos(), a.rot())),
                    a.scale(),
                    hand(a),
                    left(a),
                    shown,
                    light(i, 0),
                    a.apart());
        TrackKey.Prop b = keys.get(i + 1);
        double u = (time - a.t()) / (b.t() - a.t()), e = a.smooth() ? u : Eases.apply(a.ease(), curves, u);
        V3 scale = Place.mix(a.scale(), b.scale(), e);
        double apart = Math.clamp(Eases.lerp(a.apart(), b.apart(), e), 0, 1);
        if (tied(a, b)) { // plain numbers in between, so 720 degrees are two full turns
            V3 pos = a.smooth() ? smooth(i, u) : Place.mix(a.pos(), b.pos(), e);
            Place local = around(pos, Place.mix(a.rot(), b.rot(), e));
            return new Seen(tie.apply(a).then(local), scale, hand(a), left(a), shown, light(i, e), apart);
        }
        Place from = tie.apply(a).then(around(a.pos(), a.rot())),
                to = tie.apply(b).then(around(b.pos(), b.rot()));
        float held = (float) Eases.lerp(hand(a), hand(b), e);
        return new Seen(from.towards(to, e), scale, held, hand(b) > 0 ? left(b) : left(a), shown, light(i, e), apart);
    }

    private int before(double time) {
        int i = 0;
        while (i + 1 < keys.size() && keys.get(i + 1).t() <= time) i++;
        return i;
    }

    /** The state at a moment as a key; on the way to another tie it is the state it left. */
    TrackKey.Prop key(double time) {
        int i = before(time);
        TrackKey.Prop a = keys.get(i);
        if (i + 1 >= keys.size() || time <= a.t() || !tied(a, keys.get(i + 1))) return a;
        TrackKey.Prop b = keys.get(i + 1);
        double u = (time - a.t()) / (b.t() - a.t()), e = a.smooth() ? u : Eases.apply(a.ease(), curves, u);
        V3 pos = a.smooth() ? smooth(i, u) : Place.mix(a.pos(), b.pos(), e);
        V3 rot = Place.mix(a.rot(), b.rot(), e), scale = Place.mix(a.scale(), b.scale(), e);
        // in the middle of a change of the light a new key must not hold it back
        Optional<Lamp> now =
                lights.isEmpty() || lights.get(i).equals(lights.get(i + 1)) ? Optional.empty() : light(i, e);
        return new TrackKey.Prop(
                (int) time,
                pos,
                rot,
                scale,
                a.ease(),
                a.smooth(),
                a.on(),
                a.at(),
                a.block(),
                a.hidden(),
                now.map(Lamp::power),
                now.map(Lamp::color),
                Math.clamp(Eases.lerp(a.apart(), b.apart(), e), 0, 1));
    }

    /** The place of the origin when the thing turns around its pivot. */
    private Place around(V3 pos, V3 rot) {
        V3 p = prop.turnsAround();
        Place turned = new Place(new V3(pos.x() + p.x(), pos.y() + p.y(), pos.z() + p.z()), Place.turn(rot));
        return new Place(turned.point(new V3(-p.x(), -p.y(), -p.z())), turned.turn());
    }

    private static boolean tied(TrackKey.Prop a, TrackKey.Prop b) {
        return a.on().equals(b.on()) && a.at().equals(b.at()) && a.block().equals(b.block());
    }

    private float hand(TrackKey.Prop k) {
        return prop.item().isPresent() && k.at().filter(Contact::hand).isPresent() ? 1 : 0;
    }

    private static boolean left(TrackKey.Prop k) {
        return k.at().filter(Contact.LEFT_HAND::equals).isPresent();
    }

    private V3 smooth(int i, double u) {
        TrackKey.Prop a = keys.get(i), b = keys.get(i + 1);
        TrackKey.Prop before = i > 0 && keys.get(i - 1).smooth() && tied(keys.get(i - 1), a) ? keys.get(i - 1) : null;
        TrackKey.Prop after = b.smooth() && i + 2 < keys.size() && tied(b, keys.get(i + 2)) ? keys.get(i + 2) : null;
        double h = b.t() - a.t();
        V3 in = before == null ? V3.ZERO : speed(before, b), out = after == null ? V3.ZERO : speed(a, after);
        return new V3(
                Eases.hermite(a.pos().x(), in.x(), b.pos().x(), out.x(), h, u),
                Eases.hermite(a.pos().y(), in.y(), b.pos().y(), out.y(), h, u),
                Eases.hermite(a.pos().z(), in.z(), b.pos().z(), out.z(), h, u));
    }

    private static V3 speed(TrackKey.Prop a, TrackKey.Prop b) {
        double h = b.t() - a.t();
        return new V3(
                (b.pos().x() - a.pos().x()) / h,
                (b.pos().y() - a.pos().y()) / h,
                (b.pos().z() - a.pos().z()) / h);
    }
}
