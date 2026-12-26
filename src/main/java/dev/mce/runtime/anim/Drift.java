package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How one movement goes over into the next (D164). The next one begins at once, from wherever the body is: what is still
 * different then is kept beside it and dies away as on a soft spring, with the speed the body had. So nothing jumps, whatever
 * follows whatever, and large ways take longer than small ones. Pure math.
 */
final class Drift {
    /** After so many ticks nothing is left of it. */
    static final double LONGEST = 26;
    /** The usual {@code blend} of an animation; a smaller one makes the way over quicker, 0 cuts. */
    private static final float USUAL = 5;

    private static final Bone[] BONES = Bone.values();
    private static final Face[] FACES = Face.values();
    private static final Feature[] FEATURES = Feature.values();
    /** Radians in a tick: faster than this the speed is not carried on, a blow would swing round. */
    private static final float FAST = 0.22f;

    /** A difference that dies away: how large, how fast it changes, how soon it is gone. */
    private record Way(Vector3f far, Vector3f speed, float soon) {
        static Way of(Vector3f far, Vector3f before, double step, float ticks, float fast) {
            Vector3f speed = new Vector3f(far).sub(before).div((float) step);
            float v = speed.length();
            if (v > fast) speed.mul(fast / v);
            return far.length() + v < 1e-4f ? null : new Way(far, speed, 6 / ticks);
        }

        Vector3f at(float t) {
            float left = (float) Math.exp(-soon * t);
            return new Vector3f(far).mul((1 + soon * t) * left).fma(t * left, speed);
        }
    }

    private final Way[] turns = new Way[BONES.length], places = new Way[BONES.length];
    private final Way[] face = new Way[FACES.length], spots = new Way[FEATURES.length], sizes = new Way[FEATURES.length];
    private final float[] keep = new float[BONES.length];

    private Drift() {}

    /**
     * @param was the body at the moment the next movement begins, and {@code before} a {@code step} earlier
     * @param is what the next one wants of it at that moment, and {@code then} a step earlier
     */
    static Drift of(BodyPose was, BodyPose before, BodyPose is, BodyPose then, double step, int blend) {
        Drift d = new Drift();
        float quick = Math.min(1, blend / USUAL), least = Math.max(1, blend);
        for (Bone b : BONES) {
            int i = b.ordinal();
            Vector3f far = turn(was, is, b), old = near(turn(before, then, b), far);
            float ticks = Math.max(least, quick * Math.clamp(5 + far.length() * 6.4f, 5, 18));
            d.turns[i] = Way.of(far, old, step, ticks, FAST);
            Vector3f way = new Vector3f(was.pos(b)).sub(is.pos(b));
            ticks = Math.max(least, quick * Math.clamp(5 + way.length() * 1.2f, 5, 18));
            d.places[i] = Way.of(way, new Vector3f(before.pos(b)).sub(then.pos(b)), step, ticks, 1.5f);
            d.keep[i] = was.keep(b) - is.keep(b);
        }
        float soft = Math.max(least, quick * 7);
        for (Face f : FACES) d.face[f.ordinal()] = Way.of(new Vector3f(was.face(f)).sub(is.face(f)), new Vector3f(before.face(f)).sub(then.face(f)), step, soft, 0.3f);
        for (Feature f : FEATURES) {
            int i = f.ordinal();
            d.spots[i] = Way.of(new Vector3f(was.facePos(f)).sub(is.facePos(f)), new Vector3f(before.facePos(f)).sub(then.facePos(f)), step, soft, 0.3f);
            d.sizes[i] = Way.of(new Vector3f(was.faceSize(f)).sub(is.faceSize(f)), new Vector3f(before.faceSize(f)).sub(then.faceSize(f)), step, soft, 0.3f);
        }
        return d;
    }

    /** What is left of the difference {@code t} ticks later is put onto what the body does now. */
    void onto(BodyPose now, double t) {
        float at = (float) t;
        for (Bone b : BONES) {
            int i = b.ordinal();
            if (turns[i] != null) {
                Vector3f v = turns[i].at(at);
                if (b.joint()) now.rot(b).add(v);
                else now.turn(b, whole(v));
            }
            if (places[i] != null) now.pos(b).add(places[i].at(at));
            now.keep(b, keep[i] * Math.max(0, 1 - at / 10));
        }
        for (Face f : FACES) if (face[f.ordinal()] != null) now.face(f).add(face[f.ordinal()].at(at));
        for (Feature f : FEATURES) {
            if (spots[f.ordinal()] != null) now.facePos(f).add(spots[f.ordinal()].at(at));
            if (sizes[f.ordinal()] != null) now.faceSize(f).add(sizes[f.ordinal()].at(at));
        }
        now.touched();
    }

    // --- turns as an axis times an angle, always the short way round ---

    private static Vector3f turn(BodyPose was, BodyPose is, Bone b) {
        // a joint bends around lines of its own: its numbers say more than its turn
        if (b.joint()) return new Vector3f(was.rot(b)).sub(is.rot(b));
        return axis(was.local(b).mul(is.local(b).conjugate()));
    }

    private static Vector3f axis(Quaternionf q) {
        if (q.w < 0) q.set(-q.x, -q.y, -q.z, -q.w);
        float s = (float) Math.sqrt(q.x * q.x + q.y * q.y + q.z * q.z);
        if (s < 1e-6f) return new Vector3f(2 * q.x, 2 * q.y, 2 * q.z);
        return new Vector3f(q.x, q.y, q.z).mul(2 * (float) Math.atan2(s, q.w) / s);
    }

    /** Half a turn away both ways are as short: the one is taken that goes on with the other moment. */
    private static Vector3f near(Vector3f v, Vector3f to) {
        float a = v.length();
        if (a < 1e-4f) return v;
        Vector3f other = new Vector3f(v).mul((a - 2 * (float) Math.PI) / a);
        return other.distanceSquared(to) < v.distanceSquared(to) ? other : v;
    }

    private static Quaternionf whole(Vector3f v) {
        float a = v.length();
        return a < 1e-6f ? new Quaternionf() : new Quaternionf().rotationAxis(a, v.x / a, v.y / a, v.z / a);
    }
}
