package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Contact;
import dev.mce.data.model.V3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Puts a hand on a point (D25): finds how far the elbow bends and where the arm turns so the palm
 * lands there. Works in the model space of {@link BodyPose}; pure math, no client classes.
 */
public final class Reach {
    private static final double PIXEL = HeadView.PIXEL, NECK = HeadView.NECK;
    private static final float ELBOW = 4, PALM = 9.3f, BEND = 2.6f;

    private Reach() {}

    // --- model space and body space (blocks from the feet: forward, up, right) ---

    public static V3 toBody(Vector3f model) {
        return new V3(-model.z * PIXEL, NECK - model.y * PIXEL, -model.x * PIXEL);
    }

    public static Vector3f toModel(double forward, double up, double right) {
        return new Vector3f((float) (-right / PIXEL), (float) ((NECK - up) / PIXEL), (float) (-forward / PIXEL));
    }

    // --- where things are ---

    /** The shoulder joint of a posed body. */
    public static Vector3f shoulder(BodyPose pose, boolean right) {
        Bone arm = right ? Bone.RIGHT_ARM : Bone.LEFT_ARM;
        Vector3f at = pose.build().rest(arm, new Vector3f(right ? -5 : 5, 2, 0));
        pose.position(arm, at);
        return at;
    }

    /** The palm of a posed body. */
    public static Vector3f palm(BodyPose pose, boolean right) {
        Vector3f turn = new Vector3f();
        pose.rotation(right ? Bone.RIGHT_ARM : Bone.LEFT_ARM, turn);
        Vector3f bend = pose.bend(right ? Bone.RIGHT_FOREARM : Bone.LEFT_FOREARM);
        Vector3f hand = palm(bend == null ? new Vector3f() : bend, right, pose.build());
        return new Quaternionf()
                .rotationZYX(turn.z, turn.y, turn.x)
                .transform(hand)
                .add(shoulder(pose, right));
    }

    /** The palm from the shoulder of an arm that hangs down, with the elbow bent. */
    private static Vector3f palm(Vector3f bend, boolean right, Build build) {
        float middle = (right ? -1 : 1) * build.wide(), arm = build.body();
        Vector3f joint = new Vector3f(middle, ELBOW * arm, 0);
        Vector3f hand = new Vector3f(middle, PALM * arm, 0).sub(joint);
        return new Quaternionf()
                .rotationZYX(bend.z, bend.y, bend.x)
                .transform(hand)
                .add(joint);
    }

    /**
     * A spot on a posed body.
     *
     * @param left for spots with two sides (back, chest, waist): the body's left one
     */
    public static Vector3f point(BodyPose pose, Contact spot, boolean left, float lookPitch, float lookYaw) {
        Vector3f look = new Vector3f((float) Math.toRadians(lookPitch), (float) Math.toRadians(lookYaw), 0);
        float side = left ? 1 : -1;
        return switch (spot) {
            case RIGHT_HAND -> palm(pose, true);
            case LEFT_HAND -> palm(pose, false);
            case RIGHT_SHOULDER -> onChest(pose, -5.5f, -0.8f, 0);
            case LEFT_SHOULDER -> onChest(pose, 5.5f, -0.8f, 0);
            case RIGHT_CHEEK -> onHead(pose, look, -4.6f, -2.5f, -1.5f);
            case LEFT_CHEEK -> onHead(pose, look, 4.6f, -2.5f, -1.5f);
            case HEAD -> onHead(pose, look, 0, -8.8f, 0);
            case CHEST -> onChest(pose, side * 1.5f, 4, -2.8f);
            case BACK -> onChest(pose, side * 2, 5, 2.8f);
            case WAIST -> onChest(pose, side * 4.8f, 10, 0);
        };
    }

    private static Vector3f onChest(BodyPose pose, float x, float y, float z) {
        Vector3f at = pose.build().rest(Bone.BODY, new Vector3f(x, y, z));
        pose.position(x < 0 ? Bone.RIGHT_ARM : Bone.LEFT_ARM, at); // moves like the shoulders do
        return at;
    }

    private static Vector3f onHead(BodyPose pose, Vector3f turn, float x, float y, float z) {
        Vector3f at = pose.build().rest(Bone.HEAD, new Vector3f());
        pose.place(Bone.HEAD, at, turn);
        return new Quaternionf()
                .rotationZYX(turn.z, turn.y, turn.x)
                .transform(new Vector3f(x, y, z).mul(pose.build().head()))
                .add(at);
    }

    // --- reaching ---

    /** Moves the palm towards {@code target}; a point too far away is only reached for. */
    public static void to(BodyPose pose, boolean right, Vector3f target, float weight) {
        if (weight <= 0) return;
        Vector3f way = new Vector3f(target).sub(shoulder(pose, right));
        float far = way.length();
        if (far < 0.5f) return;
        float low = 0, high = BEND; // the further the elbow bends, the nearer the palm
        for (int i = 0; i < 18; i++) {
            float mid = (low + high) / 2;
            if (palm(new Vector3f(-mid, 0, 0), right, pose.build()).length() > far) low = mid;
            else high = mid;
        }
        Vector3f bend = new Vector3f(-low, 0, 0);
        // the elbow points down, back and a little out
        Vector3f elbow = new Vector3f(right ? -0.6f : 0.6f, 1, 0.7f);
        Quaternionf arm = turn(palm(bend, right, pose.build()), new Vector3f(0, 0, 1), way, elbow);
        pose.reach(right, arm, bend, Math.min(1, weight));
    }

    /** The turn that puts {@code main} along {@code way} with {@code side} as near to {@code hint} as it can be. */
    static Quaternionf turn(Vector3f main, Vector3f side, Vector3f way, Vector3f hint) {
        return frame(way, hint).mul(frame(main, side).transpose()).getNormalizedRotation(new Quaternionf());
    }

    /** Axes with the first one along {@code main} and the second as near to {@code hint} as it can be. */
    private static Matrix3f frame(Vector3f main, Vector3f hint) {
        Vector3f a = new Vector3f(main).normalize();
        Vector3f b = new Vector3f(hint).sub(new Vector3f(a).mul(a.dot(hint)));
        if (b.lengthSquared() < 1e-4f) b = new Vector3f(0, 1, 0).sub(new Vector3f(a).mul(a.y));
        b.normalize();
        return new Matrix3f(a, b, new Vector3f(a).cross(b));
    }
}
