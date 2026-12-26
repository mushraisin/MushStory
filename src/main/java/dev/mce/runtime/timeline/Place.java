package dev.mce.runtime.timeline;

import dev.mce.data.model.V3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A point in scene space and which way things there are turned: axes forward, up, right. Angles are
 * the usual pitch, yaw, roll in degrees: pitch looks down, yaw turns right, roll leans right.
 */
public record Place(V3 pos, Quaternionf turn) {
    public static final Place HERE = new Place(V3.ZERO, new Quaternionf());

    public static Quaternionf turn(V3 angles) {
        return new Quaternionf()
                .rotateY((float) Math.toRadians(-angles.y()))
                .rotateZ((float) Math.toRadians(-angles.x()))
                .rotateX((float) Math.toRadians(angles.z()));
    }

    /** A point counted from here, in scene space. */
    public V3 point(V3 local) {
        Vector3f v = turn.transform(new Vector3f((float) local.x(), (float) local.y(), (float) local.z()));
        return new V3(pos.x() + v.x, pos.y() + v.y, pos.z() + v.z);
    }

    /** A way in scene space, as it is seen from here. */
    public V3 back(V3 way) {
        Vector3f v = new Quaternionf(turn).conjugate().transform(new Vector3f((float) way.x(), (float) way.y(), (float)
                way.z()));
        return new V3(v.x, v.y, v.z);
    }

    /** A turn in scene space, as it is counted from here. */
    public Quaternionf inside(Quaternionf there) {
        return new Quaternionf(turn).conjugate().mul(there);
    }

    /** A place in scene space, as it is counted from here. */
    public Place inside(Place there) {
        V3 way = new V3(there.pos.x() - pos.x(), there.pos.y() - pos.y(), there.pos.z() - pos.z());
        return new Place(back(way), inside(there.turn));
    }

    /** The opposite of {@link #turn(V3)}; of the many ways to write a turn the one nearest to {@code like}. */
    public static V3 angles(Quaternionf turn, V3 like) {
        Vector3f f = turn.transform(new Vector3f(1, 0, 0));
        double pitch = -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, f.y))));
        // looking straight up or down any yaw would do
        double yaw = Math.abs(f.y) > 0.9999 ? like.y() : Math.toDegrees(Math.atan2(f.z, f.x));
        Vector3f up = turn(new V3(pitch, yaw, 0)).conjugate().mul(turn).transform(new Vector3f(0, 1, 0));
        double roll = Math.toDegrees(Math.atan2(up.z, up.y));
        V3 a = near(new V3(pitch, yaw, roll), like), b = near(new V3(180 - pitch, yaw + 180, roll + 180), like);
        return far(a, like) <= far(b, like) + 0.01 ? a : b;
    }

    private static V3 near(V3 v, V3 like) {
        return new V3(near(v.x(), like.x()), near(v.y(), like.y()), near(v.z(), like.z()));
    }

    private static double near(double v, double like) {
        return v + 360 * Math.round((like - v) / 360);
    }

    private static double far(V3 a, V3 b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()) + Math.abs(a.z() - b.z());
    }

    /** A place counted from here, in scene space. */
    public Place then(Place local) {
        return new Place(point(local.pos), new Quaternionf(turn).mul(local.turn));
    }

    /** Part of the way to another place, turning the shorter way round. */
    public Place towards(Place to, double part) {
        return new Place(mix(pos, to.pos, part), new Quaternionf(turn).slerp(to.turn, (float) part));
    }

    public static V3 mix(V3 a, V3 b, double part) {
        return new V3(Eases.lerp(a.x(), b.x(), part), Eases.lerp(a.y(), b.y(), part), Eases.lerp(a.z(), b.z(), part));
    }

    /** Which way forward points on the flat ground. */
    public float yaw() {
        Vector3f f = turn.transform(new Vector3f(1, 0, 0));
        return (float) Math.toDegrees(Math.atan2(f.z, f.x));
    }
}
