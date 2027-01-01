package dev.mce.runtime.anim;

import com.google.common.collect.MapMaker;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.V3;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.joml.Quaternionf;

/**
 * Whether a body has a bearing of its own, as an old woman has who stands bent (D253). Gestures are made for somebody who
 * stands straight; laid over such a body as they are, each nod would straighten it up for a moment. So the back and the head
 * turn from where they are, and legs and arms that only hang about stay as they were.
 */
public enum Bearing {
    NONE,
    /** Movements that are over by themselves, and poses of the arms, are laid over it; another way to stand replaces it. */
    OWN,
    /** All that is made by somebody who stands is laid over it: what goes with words. */
    GESTURE;

    static final Set<Bone> TRUNK = EnumSet.of(Bone.BODY, Bone.CHEST, Bone.HEAD);

    private record Kind(boolean stands, boolean arms, Set<Bone> rests) {}

    private static final Map<AnimDef, Kind> KNOWN = new MapMaker().weakKeys().makeMap();

    /** The bones an animation has to leave alone; empty when it takes the whole body. */
    Set<Bone> keeps(AnimDef def) {
        if (this == NONE) return Set.of();
        Kind k = KNOWN.computeIfAbsent(def, Bearing::kind);
        if (!k.stands) return Set.of();
        return this == GESTURE || !def.loop() && !def.hold() || k.arms ? k.rests : Set.of();
    }

    private static Kind kind(AnimDef def) {
        Set<Bone> free = Going.free(def);
        if (free.isEmpty()) return new Kind(false, false, Set.of());
        Set<Bone> rests = EnumSet.copyOf(free);
        rests.removeAll(TRUNK);
        boolean arms = !free.contains(Bone.RIGHT_ARM) || !free.contains(Bone.LEFT_ARM);
        return new Kind(true, arms, rests);
    }

    /** From this turn further by a part of another one. */
    static Quaternionf more(Quaternionf from, V3 by, float weight) {
        float to = (float) (Math.PI / 180);
        Quaternionf q = new Quaternionf()
                .rotationZYX((float) by.z() * to, (float) by.y() * to, (float) by.x() * to);
        return from.mul(new Quaternionf().slerp(q, weight));
    }
}
