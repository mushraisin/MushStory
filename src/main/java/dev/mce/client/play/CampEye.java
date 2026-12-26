package dev.mce.client.play;

import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** From where a camp is seen (D104): beside the player over the fire, near to somebody who talks, up to the sky. */
final class CampEye {
    /** Where it would be for a talk, for the light that falls on the one who talks. */
    Vec3 close = Vec3.ZERO;

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    /**
     * @param turn to the side, to whom the player looks, in degrees
     * @param up how far it has turned to the sky, 0 to 1
     * @param low there is a roof: instead of the sky it goes down to the fire
     * @param near how close it is to the one who talks, 0 to 1
     * @param face of the one who talks
     * @param out from the fire to them
     */
    void put(
            CameraPlacedEvent e,
            Vec3 seat,
            Vec3 fire,
            double clock,
            float turn,
            double up,
            boolean low,
            double near,
            Vec3 face,
            Vec3 out) {
        Vec3 ahead = fire.subtract(seat).multiply(1, 0, 1).normalize(), right = new Vec3(-ahead.z, 0, ahead.x);
        double sway = Math.sin(clock * 0.35) * 0.05, k = smooth(near);
        Vec3 eye = seat.add(ahead.scale(-2.5)).add(right.scale(1.5 + sway)).add(0, 1.75 + sway * 0.4, 0);
        Vec3 to = fire.add(ahead.scale(1.2)).add(0, 2.35, 0).subtract(eye);
        float yaw = yaw(to) + turn, pitch = Mth.lerp((float) smooth(up), pitch(to), low ? pitch(to) : -48);
        if (low && up > 0) {
            Vec3 by = fire.add(ahead.scale(-1.5)).add(right.scale(0.5)).add(0, 0.8, 0);
            Vec3 at = fire.add(0, 0.35, 0).subtract(by);
            eye = eye.lerp(by, smooth(up));
            yaw = Mth.rotLerp((float) smooth(up), yaw, yaw(at));
            pitch = Mth.lerp((float) smooth(up), pitch, pitch(at));
        }
        if (k > 0) {
            Vec3 beside = new Vec3(-out.z, 0, out.x);
            close = face.add(out.scale(-1.75)).add(beside.scale(0.42)).add(0, 0.12 + sway * 0.3, 0);
            Vec3 at = face.add(beside.scale(-0.05)).add(0, -0.28, 0).subtract(close);
            eye = eye.lerp(close, k);
            yaw = Mth.rotLerp((float) k, yaw, yaw(at));
            pitch = Mth.lerp((float) k, pitch, pitch(at));
        }
        e.put(eye, yaw, pitch);
    }

    /** Whether something is between the camp and the sky. */
    static boolean roofed(Vec3 seat, Vec3 ahead) {
        Vec3 from = seat.add(0, 1.8, 0), way = ahead.scale(0.67).add(0, 0.74, 0);
        var mc = Minecraft.getInstance();
        var free = new ClipContext(
                from, from.add(way.scale(120)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player);
        return mc.level.clip(free).getType() != HitResult.Type.MISS;
    }

    private static float yaw(Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(-to.x, to.z));
    }

    private static float pitch(Vec3 to) {
        return (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
    }
}
