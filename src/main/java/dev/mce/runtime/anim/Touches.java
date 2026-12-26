package dev.mce.runtime.anim;

import dev.mce.data.model.Contact;
import dev.mce.data.model.Lean;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.joml.Vector3f;

/**
 * Joins the bodies of a scene (D25): turns their arms so that hands lie where the touches of the
 * timeline want them. Touches are worked out in order, so a hand can hold a hand that itself holds on
 * to something.
 */
public final class Touches {
    /** A little less than a straight arm. */
    private static final double ARM = 0.54;

    private Touches() {}

    /** A posed body standing in scene space; look angles are those of the head against the body. */
    public record Body(V3 feet, float yaw, float lookPitch, float lookYaw, BodyPose pose) {
        public V3 toScene(Vector3f model) {
            V3 b = Reach.toBody(model);
            double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
            return new V3(feet.x() + b.x() * c - b.z() * s, feet.y() + b.y(), feet.z() + b.x() * s + b.z() * c);
        }

        public Vector3f toModel(V3 p) {
            double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
            double x = p.x() - feet.x(), z = p.z() - feet.z();
            return Reach.toModel(x * c + z * s, p.y() - feet.y(), z * c - x * s);
        }

        private V3 spot(Contact at, boolean left) {
            return toScene(Reach.point(pose, at, left, lookPitch, lookYaw));
        }

        private V3 shoulder(boolean right) {
            return toScene(Reach.shoulder(pose, right));
        }
    }

    public static void apply(List<SceneTimeline.Touching> touches, Map<String, Body> bodies) {
        apply(touches, bodies, id -> Optional.empty());
    }

    /** {@code things}: where the props of the scene are, hands can go to them too (D35). */
    public static void apply(
            List<SceneTimeline.Touching> touches, Map<String, Body> bodies, Function<String, Optional<V3>> things) {
        for (SceneTimeline.Touching now : touches) {
            TrackKey.Touch t = now.touch();
            Body who = bodies.get(t.actor());
            if (who == null) continue;
            Body other = t.to().map(bodies::get).orElse(null);
            Optional<V3> place = t.pos().or(() -> other != null ? Optional.empty() : t.to().flatMap(things));
            if (place.isPresent()) {
                for (boolean right : sides(t.hand())) reach(who, right, place.get(), t, now.weight());
            } else if (other != null && t.mutual() && t.at().hand()) {
                clasp(who, other, t, now.weight());
            } else if (other != null) {
                hold(who, other, t, now.weight());
                if (t.mutual()) hold(other, who, t, now.weight());
            }
        }
    }

    /** A hand on its way, straight from where it is, or straight away from there (D36). */
    public static void lean(Lean lean, float weight, Map<String, Body> bodies, Function<String, Optional<V3>> things) {
        Body who = bodies.get(lean.who());
        if (who == null || !lean.reaches() || weight <= 0.001f) return;
        Body other = lean.to().map(bodies::get).orElse(null);
        for (boolean right : sides(lean.hand())) {
            Optional<V3> place = lean.pos()
                    .or(() -> other != null
                            ? Optional.of(other.spot(lean.at(), right))
                            : lean.to().flatMap(things));
            if (place.isEmpty()) continue;
            V3 to = moved(place.get(), who, lean.offset()), now = who.toScene(Reach.palm(who.pose(), right));
            V3 part = Place.mix(now, to, weight * lean.power());
            Reach.to(who.pose(), right, who.toModel(part), Math.min(1, weight * 5));
        }
    }

    private static boolean[] sides(Contact.Hand hand) {
        return hand == Contact.Hand.BOTH ? new boolean[] {true, false} : new boolean[] {hand == Contact.Hand.RIGHT};
    }

    /** Two hands that meet half way, as low as the arms let them. */
    private static void clasp(Body a, Body b, TrackKey.Touch t, float weight) {
        for (boolean right : sides(t.hand())) {
            boolean theirs = t.hand() == Contact.Hand.BOTH ? !right : t.at() == Contact.RIGHT_HAND;
            V3 p = a.shoulder(right), q = b.shoulder(theirs);
            double half = Math.sqrt(sqr(p, q)) / 2;
            double drop = Math.sqrt(Math.max(0, ARM * ARM - half * half)) * 0.9;
            V3 middle = new V3((p.x() + q.x()) / 2, (p.y() + q.y()) / 2 - drop, (p.z() + q.z()) / 2);
            reach(a, right, middle, t, weight);
            V3 same = moved(middle, a, t.offset()); // both hands go to the one shifted place
            Reach.to(b.pose(), theirs, b.toModel(same), weight);
        }
    }

    private static void hold(Body who, Body other, TrackKey.Touch t, float weight) {
        for (boolean right : sides(t.hand())) {
            V3 near = who.shoulder(right), best = null;
            boolean both = t.hand() == Contact.Hand.BOTH;
            for (Contact at : both ? new Contact[] {t.at(), other(t.at())} : new Contact[] {t.at()}) {
                for (boolean left : new boolean[] {true, false}) {
                    V3 p = other.spot(at, left);
                    if (best == null || sqr(p, near) < sqr(best, near) - 1e-6) best = p;
                }
            }
            reach(who, right, best, t, weight);
        }
    }

    private static void reach(Body who, boolean right, V3 to, TrackKey.Touch t, float weight) {
        Reach.to(who.pose(), right, who.toModel(moved(to, who, t.offset())), weight);
    }

    /** {@code offset} counts from the one who touches: forward, up, right. */
    private static V3 moved(V3 p, Body who, V3 offset) {
        double a = Math.toRadians(who.yaw()), c = Math.cos(a), s = Math.sin(a);
        return new V3(
                p.x() + offset.x() * c - offset.z() * s, p.y() + offset.y(), p.z() + offset.x() * s + offset.z() * c);
    }

    private static Contact other(Contact c) {
        return switch (c) {
            case RIGHT_HAND -> Contact.LEFT_HAND;
            case LEFT_HAND -> Contact.RIGHT_HAND;
            case RIGHT_SHOULDER -> Contact.LEFT_SHOULDER;
            case LEFT_SHOULDER -> Contact.RIGHT_SHOULDER;
            case RIGHT_CHEEK -> Contact.LEFT_CHEEK;
            case LEFT_CHEEK -> Contact.RIGHT_CHEEK;
            default -> c;
        };
    }

    private static double sqr(V3 a, V3 b) {
        double x = a.x() - b.x(), y = a.y() - b.y(), z = a.z() - b.z();
        return x * x + y * y + z * z;
    }
}
