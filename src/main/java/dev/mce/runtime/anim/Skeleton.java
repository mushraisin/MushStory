package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The bones of a posed body as a tree (D45): where each one starts and ends, what carries it, and
 * what to write when it is turned or moved by hand. Model space of {@link BodyPose}; pure math.
 */
public final class Skeleton {
    /** What a bone looks like while the body stands still, from its own start: two corners. */
    private record Shape(Vector3f start, Vector3f tip, Vector3f from, Vector3f to) {}

    /**
     * One bone now.
     *
     * @param at where it starts and turns
     * @param tip its other end
     * @param carrier how what it hangs on is turned
     * @param turn how it is turned itself
     * @param rot radians, as the animations left it
     * @param pos pixels, as the animations left it
     */
    public record Joint(
            Bone bone, Vector3f at, Vector3f tip, Quaternionf carrier, Quaternionf turn, Vector3f rot, Vector3f pos) {}

    private Skeleton() {}

    /** The bone this one hangs on; null for the whole figure. */
    public static Bone parent(Bone b) {
        return switch (b) {
            case ROOT -> null;
            case BODY, RIGHT_LEG, LEFT_LEG -> Bone.ROOT;
            case CHEST -> Bone.BODY;
            case HEAD, RIGHT_ARM, LEFT_ARM -> Bone.CHEST;
            case RIGHT_FOREARM -> Bone.RIGHT_ARM;
            case LEFT_FOREARM -> Bone.LEFT_ARM;
            case RIGHT_SHIN -> Bone.RIGHT_LEG;
            case LEFT_SHIN -> Bone.LEFT_LEG;
        };
    }

    private static Shape shape(Bone b) {
        return switch (b) {
            case ROOT -> shape(0, 24, 0, 0, 0, 0, 0, 0);
            case BODY -> shape(0, 12, -6, 4, -6, 0, 2, 0);
            case CHEST -> shape(0, 6, -6, 4, -6, 0, 2, 0);
            case HEAD -> shape(0, 0, -8, 4, -8, 0, 4, 0);
            case RIGHT_ARM -> shape(-5, 2, 4, 2, -2, 4, 2, -1);
            case LEFT_ARM -> shape(5, 2, 4, 2, -2, 4, 2, 1);
            case RIGHT_FOREARM, LEFT_FOREARM -> shape(0, 4, 6, 2, 0, 6, 2, 0);
            case RIGHT_LEG -> shape(-1.9f, 12, 6, 2, 0, 6, 2, 0);
            case LEFT_LEG -> shape(1.9f, 12, 6, 2, 0, 6, 2, 0);
            case RIGHT_SHIN, LEFT_SHIN -> shape(0, 6, 6, 2, 0, 6, 2, 0);
        };
    }

    /** {@code half} the width, {@code deep} half the depth, {@code middle} sideways from the start. */
    private static Shape shape(
            float x, float y, float tip, float half, float up, float down, float deep, float middle) {
        return new Shape(
                new Vector3f(x, y, 0),
                new Vector3f(middle, tip, 0),
                new Vector3f(middle - half, up, -deep),
                new Vector3f(middle + half, down, deep));
    }

    /** {@code look}: pitch and yaw of the head against the body, radians, as the game turns it. */
    public static Joint of(BodyPose pose, Bone b, Vector3f look) {
        Shape s = shape(b);
        Vector3f at = new Vector3f(s.start), rot = new Vector3f(pose.rot(b)), pos = new Vector3f(pose.pos(b));
        Quaternionf carrier, turn;
        if (b == Bone.RIGHT_FOREARM || b == Bone.LEFT_FOREARM || b == Bone.RIGHT_SHIN || b == Bone.LEFT_SHIN) {
            Joint upper = of(pose, parent(b), look);
            carrier = upper.turn;
            at.set(upper.tip);
            turn = new Quaternionf(carrier).mul(zyx(rot));
        } else {
            carrier = pose.carrier(b);
            switch (b) {
                case ROOT -> at.add(pos);
                case BODY, CHEST -> pose.position(Bone.BODY, at);
                default -> pose.position(b, at);
            }
            if (b == Bone.ROOT || b == Bone.BODY || b == Bone.CHEST) {
                turn = new Quaternionf(carrier).mul(zyx(rot));
            } else {
                Vector3f own = b == Bone.HEAD ? new Vector3f(look) : new Vector3f();
                pose.rotation(b, own); // knows about arms held by a touch
                turn = zyx(own);
            }
        }
        Vector3f tip = turn.transform(new Vector3f(s.tip)).add(at);
        return new Joint(b, at, tip, new Quaternionf(carrier), turn, rot, pos);
    }

    /** The eight corners of a part, in model space. */
    static List<Vector3f> corners(BodyPose pose, Bone b, Vector3f look) {
        Shape s = shape(b);
        Joint j = of(pose, b, look);
        List<Vector3f> out = new ArrayList<>(8);
        for (int i = 0; i < 8; i++)
            out.add(j.turn
                    .transform(new Vector3f(
                            (i & 1) == 0 ? s.from.x : s.to.x,
                            (i & 2) == 0 ? s.from.y : s.to.y,
                            (i & 4) == 0 ? s.from.z : s.to.z))
                    .add(j.at));
        return out;
    }

    private static Quaternionf zyx(Vector3f r) {
        return new Quaternionf().rotationZYX(r.z, r.y, r.x);
    }

    // --- by hand ---

    /** What to write so that the bone is turned around a line through its start; degrees. */
    public static V3 turned(Joint j, Vector3f axis, float degrees, Vector3f look) {
        Quaternionf whole = new Quaternionf()
                .rotationAxis((float) Math.toRadians(degrees), axis)
                .mul(j.turn);
        return write(j.carrier, whole, j.rot, j.bone == Bone.HEAD ? look : null);
    }

    /** What to write so that the start of the bone goes {@code by} in model space; pixels. */
    public static V3 moved(Joint j, Vector3f by) {
        Vector3f p = new Quaternionf(j.carrier)
                .conjugate()
                .transform(new Vector3f(by))
                .add(j.pos);
        return new V3(-p.x, -p.y, -p.z);
    }

    /**
     * How a bone turns against what carries it, in degrees, by the shorter way from {@code rot}.
     * {@code look} is only for the head, which adds to where the character looks.
     */
    static V3 write(Quaternionf carrier, Quaternionf whole, Vector3f rot, Vector3f look) {
        Vector3f own = new Vector3f();
        BodyPose.angles(new Quaternionf(carrier).conjugate().mul(whole), own);
        if (look != null) own.sub(look);
        Vector3f one = nearest(own, rot), pi = new Vector3f((float) Math.PI, 0, (float) Math.PI);
        // the same turn written in two ways: with a look added it is only one of them
        Vector3f other = nearest(new Vector3f(own.x, (float) Math.PI - own.y, own.z).add(pi), rot);
        boolean second = look == null && other.distanceSquared(rot) < one.distanceSquared(rot) - 1e-3f;
        Vector3f r = second ? other : one;
        return new V3(Math.toDegrees(r.x), Math.toDegrees(r.y), Math.toDegrees(r.z));
    }

    private static Vector3f nearest(Vector3f a, Vector3f to) {
        return new Vector3f(near(a.x, to.x), near(a.y, to.y), near(a.z, to.z));
    }

    private static float near(float a, float to) {
        double full = Math.PI * 2;
        return (float) (a - full * Math.round((a - to) / full));
    }

    // --- the shape of a bone ---

    /** The eight corners of the bone; bit 1 is x, 2 is y, 4 is z. Empty for the whole figure. */
    public static List<Vector3f> corners(Joint j) {
        if (j.bone == Bone.ROOT) return List.of();
        Shape s = shape(j.bone);
        Vector3f[] out = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            Vector3f p = new Vector3f(
                    (i & 1) == 0 ? s.from.x : s.to.x,
                    (i & 2) == 0 ? s.from.y : s.to.y,
                    (i & 4) == 0 ? s.from.z : s.to.z);
            out[i] = j.turn.transform(p).add(j.at);
        }
        return List.of(out);
    }

    /** How far along a line the bone is hit, or infinity. */
    public static float hit(Joint j, Vector3f from, Vector3f way) {
        if (j.bone == Bone.ROOT) return Float.POSITIVE_INFINITY;
        Shape s = shape(j.bone);
        Quaternionf back = new Quaternionf(j.turn).conjugate();
        Vector3f o = back.transform(new Vector3f(from).sub(j.at)), d = back.transform(new Vector3f(way));
        float in = Float.NEGATIVE_INFINITY, out = Float.POSITIVE_INFINITY;
        for (int i = 0; i < 3; i++) {
            float a = s.from.get(i) - o.get(i), b = s.to.get(i) - o.get(i), v = d.get(i);
            if (Math.abs(v) < 1e-6f) {
                if (a > 0 || b < 0) return Float.POSITIVE_INFINITY;
                continue;
            }
            in = Math.max(in, Math.min(a / v, b / v));
            out = Math.min(out, Math.max(a / v, b / v));
        }
        return in <= out && out >= 0 ? Math.max(0, in) : Float.POSITIVE_INFINITY;
    }
}
