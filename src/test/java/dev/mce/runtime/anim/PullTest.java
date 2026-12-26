package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Easing;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class PullTest {
    private static final V3 NONE = V3.ZERO;

    /** A crooked figure: everything that carries the limbs is turned. */
    private static Map<Bone, V3> crooked() {
        Map<Bone, V3> m = new HashMap<>();
        m.put(Bone.ROOT, new V3(5, 40, -8));
        m.put(Bone.BODY, new V3(20, -15, 10));
        m.put(Bone.CHEST, new V3(12, 25, -5));
        m.put(Bone.HEAD, new V3(-10, 20, 4));
        m.put(Bone.RIGHT_ARM, new V3(-60, 10, 20));
        m.put(Bone.RIGHT_FOREARM, new V3(-40, 0, 0));
        m.put(Bone.LEFT_LEG, new V3(-30, 5, -5));
        m.put(Bone.LEFT_SHIN, new V3(35, 0, 0));
        return m;
    }

    private static BodyPose pose(Map<Bone, V3> rot, Map<Bone, V3> pos) {
        BodyPose out = new BodyPose();
        out.add(new AnimDef(1, false, true, 0, List.of(key(rot, pos)), List.of()), 0, 1);
        return out;
    }

    private static AnimDef.Key key(Map<Bone, V3> rot, Map<Bone, V3> pos) {
        return new AnimDef.Key(0, Easing.LINEAR, rot, pos, Map.of());
    }

    @Test
    void theEndOfAPartGoesWhereItIsPulled() {
        Vector3f look = new Vector3f(0.2f, 0.3f, 0);
        for (Pull.Grip g : Pull.Grip.values()) {
            for (boolean still : new boolean[] {true, false}) {
                Map<Bone, V3> rot = still ? new HashMap<>(Map.of(Bone.ROOT, NONE)) : crooked();
                Map<Bone, V3> pos = new HashMap<>(Map.of(Bone.ROOT, new V3(1, -2, 3)));
                Pull p = new Pull(pose(rot, pos), g, look);
                Vector3f to = p.end().add(1.5f, -1.2f, -2);
                Pull.Change c = p.to(to);
                rot.putAll(c.rot());
                pos.putAll(c.pos());
                Vector3f got = new Pull(pose(rot, pos), g, look).end();
                // a part of one bone only turns: its end is on the line, not farther
                float apart = g.lower == null && g != Pull.Grip.ROOT ? 2.3f : 0.15f;
                assertTrue(got.distance(to) < apart, g + " " + still + ": " + got.sub(to) + " off " + c);
            }
        }
    }

    @Test
    void theHandIsWhereTouchesSeeIt() {
        BodyPose pose = pose(crooked(), Map.of());
        assertTrue(new Pull(pose, Pull.Grip.RIGHT_HAND, new Vector3f()).end().distance(Reach.palm(pose, true)) < 0.01f);
    }

    @Test
    void aTwistLeavesTheEndInPlace() {
        for (Pull.Grip g : Pull.Grip.values()) {
            if (g == Pull.Grip.ROOT) continue; // it turns around where it stands
            Map<Bone, V3> rot = crooked();
            Pull p = new Pull(pose(rot, Map.of()), g, new Vector3f());
            rot.putAll(p.twist(30).rot());
            Vector3f got = new Pull(pose(rot, Map.of()), g, new Vector3f()).end();
            assertTrue(got.distance(p.end()) < 0.05f, g + ": " + got + " not " + p.end());
        }
    }

    @Test
    void aFreeKeyGivesTheBodyBack() {
        Map<Bone, V3> up = Map.of(Bone.RIGHT_ARM, new V3(-90, 0, 0));
        TrackKey.Pose on = new TrackKey.Pose(20, Easing.LINEAR, up, Map.of(), Map.of(), Map.of(), Map.of(), false);
        TrackKey.Pose off =
                new TrackKey.Pose(40, Easing.LINEAR, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), true);
        PoseLayer layer = new PoseLayer(new Track(Track.Type.POSE, Optional.of("player"), false, List.of(on, off)));
        assertEquals(0, layer.weight(10), 1e-4);
        assertEquals(0.5, layer.weight(17), 1e-4);
        assertEquals(1, layer.weight(20), 1e-4);
        assertEquals(0.5, layer.weight(30), 1e-4);
        assertEquals(0, layer.weight(50), 1e-4);
        BodyPose out = new BodyPose();
        layer.add(out, 20);
        assertEquals(-Math.PI / 2, out.rot(Bone.RIGHT_ARM).x, 1e-4);
    }
}
