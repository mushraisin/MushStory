package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Bone;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where the eyes of an animated body are and how they are turned (D23), for shots through the
 * eyes of the player. Offsets are in blocks from the feet, along the body: forward, up, right.
 * Angles are Minecraft ones: pitch down, yaw relative to the body, roll clockwise.
 */
public record HeadView(double forward, double up, double right, float pitch, float yaw, float roll) {
    /** The player model is drawn a little smaller than its pixels. */
    static final double PIXEL = 0.9375 / 16;

    static final double NECK = 1.501 * 0.9375;
    /** From the neck to the eyes: up to eye height, and a little forward so the chest is not in view. */
    private static final Vector3f EYE = new Vector3f(0, (float) (-(1.62 - NECK) / PIXEL), -2.5f);

    public static HeadView of(BodyPose pose, float lookPitch, float lookYaw) {
        Build build = pose.build();
        Vector3f at = build.rest(Bone.HEAD, new Vector3f());
        Vector3f turn = new Vector3f((float) Math.toRadians(lookPitch), (float) Math.toRadians(lookYaw), 0);
        pose.place(Bone.HEAD, at, turn);
        Quaternionf q = new Quaternionf().rotationZYX(turn.z, turn.y, turn.x);
        Vector3f eye = q.transform(new Vector3f(EYE).mul(build.head())).add(at);
        Vector3f front = q.transform(new Vector3f(0, 0, -1));
        Vector3f top = q.transform(new Vector3f(0, -1, 0));
        // model axes to body axes: forward = -z, up = -y, right = -x
        double f = -front.z, u = -front.y, r = -front.x;
        double flat = Math.sqrt(f * f + r * r);
        double yaw = flat < 1e-4 ? Math.toRadians(lookYaw) : Math.atan2(r, f);
        double pitch = -Math.atan2(u, flat);
        double tf = -top.z, tu = -top.y, tr = -top.x;
        // how far the top of the head leans from "straight up" for this look direction
        double side = tr * Math.cos(yaw) - tf * Math.sin(yaw);
        double upright = tu * Math.cos(pitch) + (tf * Math.cos(yaw) + tr * Math.sin(yaw)) * Math.sin(pitch);
        return new HeadView(
                -eye.z * PIXEL,
                NECK - eye.y * PIXEL,
                -eye.x * PIXEL,
                (float) Math.toDegrees(pitch),
                (float) Math.toDegrees(yaw),
                (float) Math.toDegrees(Math.atan2(side, upright)));
    }
}
