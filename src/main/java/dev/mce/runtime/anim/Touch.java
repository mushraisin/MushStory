package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Rest;
import dev.mce.data.model.AnimDef.Rest.Side;
import java.util.Optional;
import org.joml.Vector3f;

/**
 * What of the body lies on a block, in pixels (D164). The author only says which side it is; how far that is from the middle is
 * measured from the pose itself. Pure math.
 *
 * @param gap from the middle between the feet to the side of the block
 * @param high how high above the ground it is touched; for a table where its top is
 */
public record Touch(Side side, double gap, double high) {
    private static final Bone[] TRUNK = {Bone.BODY, Bone.CHEST};
    private static final Bone[] LEGS = {Bone.RIGHT_LEG, Bone.LEFT_LEG, Bone.RIGHT_SHIN, Bone.LEFT_SHIN};
    private static final Bone[] HANDS = {Bone.RIGHT_FOREARM, Bone.LEFT_FOREARM};
    /** A body is pressed to a wall a little, and stands off a table a little. */
    private static final double PRESSED = 0.3, OFF = 0.7;
    /** Nearer to a table there is no room for the body itself. */
    private static final double ROOM = 5;

    public static Optional<Touch> of(AnimDef def) {
        return def.rest().map(r -> of(def, r));
    }

    private static Touch of(AnimDef def, Rest r) {
        double high = r.high().orElseGet(() -> usual(def, r.side()));
        return new Touch(r.side(), r.gap().orElseGet(() -> measured(def, r.side(), high)), high);
    }

    /** Shoulders of one who stands, of one who sits; the top of a whole block. */
    private static double usual(AnimDef def, Side side) {
        if (side == Side.TABLE) return 16;
        BodyPose p = new BodyPose();
        p.add(def, def.length() * 0.5 + def.into() * 0.5, 1);
        double chest = 24 - Skeleton.of(p, Bone.CHEST, new Vector3f()).tip().y;
        return side == Side.FRONT ? Math.max(4, chest - 8) : Math.max(4, chest - 1);
    }

    private static double measured(AnimDef def, Side side, double high) {
        double sum = 0;
        int n = 0;
        for (double t = def.into(); t <= def.length(); t += 2, n++) {
            BodyPose p = new BodyPose();
            p.add(def, t, 1);
            sum += switch (side) {
                case BACK -> far(p, 2, 1, 99, TRUNK);
                case RIGHT -> far(p, 0, -1, 99, Bone.CHEST, Bone.RIGHT_ARM);
                case LEFT -> far(p, 0, 1, 99, Bone.CHEST, Bone.LEFT_ARM);
                case FRONT -> far(p, 2, -1, 99, HANDS);
                case TABLE -> Math.max(far(p, 2, -1, high, LEGS), far(p, 2, -1, high, TRUNK));
            };
        }
        double mean = sum / Math.max(1, n);
        return Math.clamp(side == Side.TABLE ? Math.max(ROOM, mean + OFF) : mean - PRESSED, 0, 32);
    }

    /** The farthest corner of these parts along an axis of the model, of what is lower than {@code under}. */
    private static double far(BodyPose p, int axis, int sign, double under, Bone... parts) {
        double most = -32;
        for (Bone b : parts)
            for (Vector3f c : Skeleton.corners(p, b, new Vector3f()))
                if (24 - c.y < under) most = Math.max(most, sign * c.get(axis));
        return most;
    }
}
