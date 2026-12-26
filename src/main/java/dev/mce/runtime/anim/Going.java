package dev.mce.runtime.anim;

import com.google.common.collect.MapMaker;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.V3;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What of an animation somebody keeps who goes at the same time (D188). Most are made for a body that stands: a nod, a wave,
 * breathing. Laid over a walk they would hold the legs, and the body slides. So the legs, and whatever hangs about without
 * doing anything, belong to the walk; an animation with steps or a pose of its own, a kick, a roll, sitting, keeps all of it.
 */
final class Going {
    private static final Set<Bone> LEGS =
            EnumSet.of(Bone.ROOT, Bone.RIGHT_LEG, Bone.RIGHT_SHIN, Bone.LEFT_LEG, Bone.LEFT_SHIN);
    /** Pixels: a foot that never goes further from its place stands, and so does a body that never comes down lower. */
    private static final double ASIDE = 3.5, OFF = 1.7, DOWN = 3;
    /** Degrees: an arm that never does more than this only hangs. */
    private static final double HANGS = 22;
    /** What was worked out once; it goes when the animation goes. */
    private static final Map<AnimDef, Set<Bone>> KNOWN = new MapMaker().weakKeys().makeMap();

    private Going() {}

    /** The bones a walk has for itself while this animation is on. */
    static Set<Bone> free(AnimDef def) {
        return KNOWN.computeIfAbsent(def, Going::of);
    }

    private static Set<Bone> of(AnimDef def) {
        Set<Bone> out = EnumSet.noneOf(Bone.class);
        if (!stands(def)) return out;
        for (Bone b : Bone.values()) if (LEGS.contains(b) || hangs(def, b)) out.add(b);
        return out;
    }

    private static boolean hangs(AnimDef def, Bone b) {
        if (b == Bone.HEAD) return false; // a nod is small and still meant
        for (AnimDef.Key k : def.keys()) {
            if (most(k.rot().get(b)) > HANGS || most(k.pos().get(b)) > 1) return false;
        }
        return def.binds().isEmpty();
    }

    private static double most(V3 v) {
        return v == null ? 0 : Math.max(Math.abs(v.x()), Math.max(Math.abs(v.y()), Math.abs(v.z())));
    }

    static boolean stands(AnimDef def) {
        for (AnimDef.Key k : def.keys()) {
            if (most(k.pos().get(Bone.ROOT)) > DOWN || most(k.rot().get(Bone.ROOT)) > HANGS) return false;
            BodyPose p = new BodyPose();
            p.add(def, k.t(), 1);
            for (int side = -1; side <= 1; side += 2) {
                Vector3f f = foot(p, side);
                if (Math.hypot(f.x - side * HIP, f.z) > ASIDE || Math.abs(BodyPose.FEET - f.y) > OFF) return false;
            }
        }
        return true;
    }

    private static final float HIP = 1.9f, KNEE = 6;

    /** Where the sole of a foot is, {@code side} 1 for the left. */
    private static Vector3f foot(BodyPose p, int side) {
        Vector3f at = new Vector3f(side * HIP, BodyPose.WAIST, 0), turn = new Vector3f();
        p.place(side < 0 ? Bone.RIGHT_LEG : Bone.LEFT_LEG, at, turn);
        Vector3f low = new Vector3f(0, KNEE, 0), bend = p.bend(side < 0 ? Bone.RIGHT_SHIN : Bone.LEFT_SHIN);
        if (bend != null) new Quaternionf().rotationZYX(bend.z, bend.y, bend.x).transform(low);
        return new Quaternionf().rotationZYX(turn.z, turn.y, turn.x).transform(low.add(0, KNEE, 0)).add(at);
    }
}
