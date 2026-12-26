package dev.mce.client.scene;

import dev.mce.data.model.V3;
import net.minecraft.util.Mth;

/** Where a body stands and looks, in scene space. */
record Stance(V3 feet, float yaw, float headPitch, float headYaw) {
    private static final float NECK_LIMIT = 70;

    /** A head turns only so far, then the body follows. */
    static Stance turned(V3 feet, float yaw, float[] head) {
        float turn = Mth.wrapDegrees(head[1] - yaw);
        float body = yaw + turn - Mth.clamp(turn, -NECK_LIMIT, NECK_LIMIT);
        return new Stance(feet, body, head[0], body + Mth.clamp(turn, -NECK_LIMIT, NECK_LIMIT));
    }

    /** {@code forward, up, right} of a body turned by {@code yaw}, added to a point in scene space. */
    static V3 along(V3 from, float yaw, double forward, double up, double right) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
        return new V3(from.x() + forward * c - right * s, from.y() + up, from.z() + forward * s + right * c);
    }
}
