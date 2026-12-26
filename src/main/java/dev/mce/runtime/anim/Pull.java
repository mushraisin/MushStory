package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.V3;
import java.util.EnumMap;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One part of a body taken by its end (D43): pulled to a point, the bones turn so that it gets there;
 * an arm or a leg bends in the middle. Made when the part is taken, so a long pull does not drift.
 * Works in the model space of {@link BodyPose}; pure math, no client classes.
 */
public final class Pull {
    /** What can be taken. {@code far} is the end of the bone, {@code joint} where a limb bends. */
    public enum Grip {
        HEAD(Bone.HEAD, null, 0, -8),
        CHEST(Bone.CHEST, null, 0, 0),
        BODY(Bone.BODY, null, 0, 6),
        ROOT(Bone.ROOT, null, 0, 13),
        RIGHT_HAND(Bone.RIGHT_ARM, Bone.RIGHT_FOREARM, 4, 9.3f),
        LEFT_HAND(Bone.LEFT_ARM, Bone.LEFT_FOREARM, 4, 9.3f),
        RIGHT_FOOT(Bone.RIGHT_LEG, Bone.RIGHT_SHIN, 6, 11),
        LEFT_FOOT(Bone.LEFT_LEG, Bone.LEFT_SHIN, 6, 11);

        public final Bone bone;
        public final Bone lower;
        final float joint, far;

        Grip(Bone bone, Bone lower, float joint, float far) {
            this.bone = bone;
            this.lower = lower;
            this.joint = joint;
            this.far = far;
        }

        boolean arm() {
            return this == RIGHT_HAND || this == LEFT_HAND;
        }

        private boolean right() {
            return this == RIGHT_HAND || this == RIGHT_FOOT;
        }

        /** Where the limb starts, in a body that stands still. */
        private Vector3f start() {
            float side = right() ? -1 : 1;
            return arm() ? new Vector3f(side * 5, 2, 0) : new Vector3f(side * 1.9f, 12, 0);
        }
    }

    /** New values for the bones: degrees, and pixels for the place of the whole figure. */
    public record Change(Map<Bone, V3> rot, Map<Bone, V3> pos) {}

    private static final float MOST = 2.6f, STRAIGHT = 0.12f;

    private final Grip grip;
    private final Vector3f pivot, end, look, hint = new Vector3f();
    private final Quaternionf carrier, turn;
    private final Vector3f bend, rot, pos;

    /** {@code look}: pitch and yaw of the head against the body, radians, as the game turns it. */
    public Pull(BodyPose pose, Grip grip, Vector3f look) {
        this.grip = grip;
        this.look = grip == Grip.HEAD ? look : new Vector3f();
        carrier = pose.carrier(grip.bone);
        rot = new Vector3f(pose.rot(grip.bone));
        pos = new Vector3f(pose.pos(grip.bone));
        Vector3f own = new Vector3f(this.look);
        if (grip.lower != null) {
            pivot = grip.start();
            pose.position(grip.bone, pivot);
            pose.rotation(grip.bone, own);
            bend = new Vector3f(pose.rot(grip.lower));
        } else {
            bend = new Vector3f();
            pivot = switch (grip) {
                case HEAD -> new Vector3f();
                case CHEST -> new Vector3f(0, 6, 0);
                case BODY -> new Vector3f(0, 12, 0);
                default -> new Vector3f(0, 24, 0).add(pos);
            };
            if (grip != Grip.ROOT) pose.position(grip == Grip.HEAD ? Bone.HEAD : Bone.BODY, pivot);
            if (grip == Grip.HEAD) pose.rotation(Bone.HEAD, own);
        }
        turn = grip == Grip.HEAD || grip.lower != null
                ? new Quaternionf().rotationZYX(own.z, own.y, own.x)
                : new Quaternionf(carrier).mul(new Quaternionf().rotationZYX(rot.z, rot.y, rot.x));
        end = turn.transform(far(bend)).add(pivot);
        // a bent limb stays in its plane, a straight one bends the way people do
        Vector3f side = new Vector3f(0, 0, grip.arm() ? 1 : -1);
        if (Math.abs(bend.x) > STRAIGHT) turn.transform(side, hint);
        else if (grip.arm()) hint.set(grip.right() ? -0.6f : 0.6f, 1, 0.7f);
        else carrier.transform(new Vector3f(0, 0.2f, -1), hint);
    }

    /** Where the end of this part is. */
    public Vector3f end() {
        return new Vector3f(end);
    }

    /** The end of the bone from its pivot. */
    private Vector3f far(Vector3f bend) {
        if (grip.lower == null) {
            float from = switch (grip) {
                case CHEST -> 6;
                case BODY -> 12;
                case ROOT -> 24;
                default -> 0;
            };
            return new Vector3f(0, grip.far - from, 0);
        }
        float middle = grip.arm() ? (grip.right() ? -1 : 1) : 0;
        return new Quaternionf()
                .rotationZYX(bend.z, bend.y, bend.x)
                .transform(new Vector3f(0, grip.far - grip.joint, 0))
                .add(middle, grip.joint, 0);
    }

    /** Pulls the end to a point; one that is too far away is only reached for. */
    public Change to(Vector3f target) {
        Change out = change();
        if (grip == Grip.ROOT) {
            Vector3f by = new Vector3f(target).sub(end);
            out.pos.put(Bone.ROOT, new V3(-pos.x - by.x, -pos.y - by.y, -pos.z - by.z));
            return out;
        }
        Vector3f way = new Vector3f(target).sub(pivot);
        if (way.length() < 0.5f) return out;
        if (grip.lower == null) {
            Vector3f from = new Vector3f(end).sub(pivot), axis = new Vector3f(from).cross(way);
            if (axis.length() < 1e-4f) return out;
            put(
                    out,
                    new Quaternionf()
                            .rotationAxis(from.angle(way), axis.normalize())
                            .mul(turn));
            return out;
        }
        float sign = grip.arm() ? -1 : 1, low = 0, high = MOST; // the more it bends, the nearer the end
        for (int i = 0; i < 18; i++) {
            float mid = (low + high) / 2;
            if (far(new Vector3f(sign * mid, 0, 0)).length() > way.length()) low = mid;
            else high = mid;
        }
        Vector3f fold = new Vector3f(sign * low, 0, 0);
        out.rot.put(grip.lower, degrees(fold));
        put(out, Reach.turn(far(fold), new Vector3f(0, 0, grip.arm() ? 1 : -1), way, hint));
        return out;
    }

    /** Turns the part around the line from its start to its end, the whole figure around itself. */
    public Change twist(float degrees) {
        Change out = change();
        Vector3f axis = grip == Grip.ROOT
                ? new Vector3f(0, -1, 0)
                : new Vector3f(end).sub(pivot).normalize();
        put(
                out,
                new Quaternionf()
                        .rotationAxis((float) Math.toRadians(degrees), axis)
                        .mul(turn));
        return out;
    }

    private static Change change() {
        return new Change(new EnumMap<>(Bone.class), new EnumMap<>(Bone.class));
    }

    private void put(Change out, Quaternionf whole) {
        out.rot.put(grip.bone, Skeleton.write(carrier, whole, rot, grip == Grip.HEAD ? look : null));
    }

    private static V3 degrees(Vector3f r) {
        return new V3(Math.toDegrees(r.x), Math.toDegrees(r.y), Math.toDegrees(r.z));
    }
}
