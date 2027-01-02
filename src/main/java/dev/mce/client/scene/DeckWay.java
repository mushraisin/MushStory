package dev.mce.client.scene;

import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.PropPath;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Where a piece of the world is at one moment, as a way between two spaces: the world, and the world as it was when the
 * piece still stood in it. In the second one all its blocks lie straight, however it is turned (D276).
 */
record DeckWay(Vector3d at, Quaterniond turn, Vector3d size, Quaterniond out, Vector3d from) {
    static DeckWay of(AnchorFrame f, V3 origin, PropPath.Seen s) {
        Quaterniond out = new Quaterniond().rotateY(-Math.toRadians(90 + f.yaw()));
        V3 at = f.toWorld(s.origin().pos()), from = f.toWorld(origin);
        return new DeckWay(
                new Vector3d(at.x(), at.y(), at.z()),
                new Quaterniond(out).mul(new Quaterniond(s.origin().turn())).normalize(),
                new Vector3d(s.scale().x(), s.scale().y(), s.scale().z()),
                out,
                new Vector3d(from.x(), from.y(), from.z()));
    }

    Vec3 toWorld(Vec3 p) {
        Vec3 d = way(new Vec3(p.x - from.x, p.y - from.y, p.z - from.z));
        return new Vec3(at.x + d.x, at.y + d.y, at.z + d.z);
    }

    Vec3 toLocal(Vec3 w) {
        Vec3 d = back(new Vec3(w.x - at.x, w.y - at.y, w.z - at.z));
        return new Vec3(from.x + d.x, from.y + d.y, from.z + d.z);
    }

    /** A way in the piece as it goes in the world. */
    Vec3 way(Vec3 d) {
        Vector3d v = out.transformInverse(new Vector3d(d.x, d.y, d.z));
        turn.transform(v.mul(size));
        return new Vec3(v.x, v.y, v.z);
    }

    /** A way in the world as it goes in the piece. */
    Vec3 back(Vec3 d) {
        Vector3d v = turn.transformInverse(new Vector3d(d.x, d.y, d.z));
        out.transform(v.div(size));
        return new Vec3(v.x, v.y, v.z);
    }

    /** Degrees it is turned on the flat ground, as players count them. */
    double yaw() {
        Vector3d f = turn.transform(new Vector3d(1, 0, 0));
        return Math.toDegrees(Math.atan2(f.z, f.x));
    }

    double wide() {
        return (size.x + size.z) / 2;
    }
}
