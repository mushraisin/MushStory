package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bind;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Limb;
import dev.mce.data.model.V3;
import java.util.Optional;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Hands and feet tied to something while an animation plays (D47): a foot stays where it stands when the
 * body goes down, a hand stays on the head when the head turns. Pure math in model space.
 */
public final class Binds {
    private static final Vector3f NO_LOOK = new Vector3f();

    private Binds() {}

    public static Pull.Grip grip(Limb l) {
        return switch (l) {
            case RIGHT_HAND -> Pull.Grip.RIGHT_HAND;
            case LEFT_HAND -> Pull.Grip.LEFT_HAND;
            case RIGHT_FOOT -> Pull.Grip.RIGHT_FOOT;
            case LEFT_FOOT -> Pull.Grip.LEFT_FOOT;
        };
    }

    /** Where a tied spot is now; without a bone it is counted from the ground under the figure. */
    public static Vector3f place(BodyPose pose, Optional<Bone> to, V3 at) {
        Vector3f p = new Vector3f((float) -at.x(), (float) -at.y(), (float) -at.z());
        if (to.isEmpty()) return p.add(0, 24, 0);
        Skeleton.Joint j = Skeleton.of(pose, to.get(), NO_LOOK);
        return j.turn().transform(p).add(j.at());
    }

    /** The other way round: how to write a point of the model for a tie. */
    public static V3 spot(BodyPose pose, Optional<Bone> to, Vector3f model) {
        Vector3f p = new Vector3f(model);
        if (to.isEmpty()) {
            p.sub(0, 24, 0);
        } else {
            Skeleton.Joint j = Skeleton.of(pose, to.get(), NO_LOOK);
            new Quaternionf(j.turn()).conjugate().transform(p.sub(j.at()));
        }
        return new V3(-p.x, -p.y, -p.z);
    }

    /** How strong a tie is at a time: it takes hold and lets go over {@code blend} ticks. */
    static float weight(AnimDef def, Bind b, double time) {
        int until = b.until().orElse(def.length());
        if (time < b.from() || time > until) return 0;
        double blend = Math.max(1e-3, b.blend());
        double in = b.from() == 0 ? 1 : (time - b.from()) / blend;
        double out = until >= def.length() ? 1 : (until - time) / blend;
        return (float) Play.smooth(Math.min(1, Math.min(in, out)));
    }

    /** Feet first: a hand may be tied to a knee. */
    static void apply(BodyPose pose, AnimDef def, double time, float weight) {
        for (boolean hands : new boolean[] {false, true}) {
            for (Bind b : def.binds()) {
                float w = weight(def, b, time) * weight;
                Pull.Grip g = grip(b.part());
                if (g.arm() != hands || w <= 0) continue;
                pose.lean(new Pull(pose, g, NO_LOOK).to(place(pose, b.to(), b.at())), w);
            }
        }
    }
}
