package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Bone;
import org.joml.Vector3f;

/**
 * How long the parts of a body are against those of a player (D218). Somebody tall has long legs above all, then a
 * longer body and arms; they are hardly wider and the head stays nearly as it is, so a child has a large one.
 */
public record Build(float legs, float body, float wide, float head) {
    public static final Build USUAL = new Build(1, 1, 1, 1);

    /** @param grown how much taller than a player */
    public static Build of(float grown) {
        if (Math.abs(grown - 1) < 1e-3f) return USUAL;
        float more = grown - 1, head = 1 + more * 0.35f;
        float rest = (32 * grown - 8 * head) / 24; // of 32 pixels the head has 8, the body and the legs 12 each
        float legs = 1 + (rest - 1) * 1.12f;
        return new Build(legs, 2 * rest - legs, 1 + more * 0.4f, head);
    }

    /** Where the legs begin, in the space of {@link BodyPose}. */
    float waist() {
        return BodyPose.FEET - (BodyPose.FEET - BodyPose.WAIST) * legs;
    }

    float chest() {
        return waist() - (BodyPose.WAIST - BodyPose.CHEST) * body;
    }

    /** Where a joint of a player is on this body while it stands still. */
    public Vector3f rest(Bone part, Vector3f at) {
        if (this == USUAL) return at;
        boolean leg = part == Bone.RIGHT_LEG || part == Bone.LEFT_LEG;
        at.x *= wide;
        at.z *= wide;
        at.y = leg ? BodyPose.FEET - (BodyPose.FEET - at.y) * legs : waist() - (BodyPose.WAIST - at.y) * body;
        return at;
    }
}
