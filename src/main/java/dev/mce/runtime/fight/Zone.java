package dev.mce.runtime.fight;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * A place on the ground where a blow comes. Only numbers: the server asks who stands in it, the client draws it.
 *
 * @param yaw where it points, for an arc and a lane
 * @param size the radius, half the width of a lane
 * @param length of a lane
 */
public record Zone(Shape shape, Vec3 pos, float yaw, float size, float length) {
    public enum Shape {
        ARC,
        DISC,
        LANE,
        /** Runs outwards until it is {@code size} wide. */
        RING
    }

    /** Half of the angle of an arc in degrees. */
    public static final float ARC = 65;
    /** Who is higher than this over the ground of it is not hit. */
    private static final double HIGH = 2.2, LOW = -1.5;

    private static final double WIDE = 0.75, OVER = 0.45;

    public static Zone disc(Vec3 pos, double r) {
        return new Zone(Shape.DISC, pos, 0, (float) r, 0);
    }

    /** @param part how far a ring has run, 0..1 */
    public boolean hits(Vec3 who, float part) {
        double x = who.x - pos.x, y = who.y - pos.y, z = who.z - pos.z, far = Math.sqrt(x * x + z * z);
        if (y > HIGH || y < LOW) return false;
        double a = Math.toRadians(yaw), ahead = -Math.sin(a) * x + Math.cos(a) * z;
        return switch (shape) {
            case DISC -> far <= size;
            case ARC -> far <= size && (far < 0.8 || ahead / far >= Mth.cos(ARC * Mth.DEG_TO_RAD));
            case LANE -> ahead >= -0.5 && ahead <= length && Math.abs(Math.cos(a) * x + Math.sin(a) * z) <= size;
            case RING -> y < OVER && Math.abs(far - size * part) < WIDE;
        };
    }
}
