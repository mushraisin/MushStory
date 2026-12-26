package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Easing;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class SkeletonTest {
    private static final Vector3f LOOK = new Vector3f(0.2f, -0.3f, 0);

    private static BodyPose pose(Map<Bone, V3> rot, Map<Bone, V3> pos) {
        BodyPose out = new BodyPose();
        var key = new AnimDef.Key(0, Easing.LINEAR, rot, pos, Map.of());
        out.add(new AnimDef(1, false, true, 0, List.of(key), List.of()), 0, 1);
        return out;
    }

    private static Map<Bone, V3> crooked() {
        Map<Bone, V3> m = new EnumMap<>(Bone.class);
        int i = 0;
        for (Bone b : Bone.values()) m.put(b, new V3(12 + 5 * i, 8 - 3 * i, 4 * i++ - 15));
        return m;
    }

    private static void near(Vector3f a, Vector3f b, String what) {
        assertTrue(a.distance(b) < 0.02f, what + ": " + a + " and " + b);
    }

    @Test
    void aBoneTurnsAroundAnyLineAsFarAsAsked() {
        for (Bone b : Bone.values()) {
            Map<Bone, V3> rot = crooked();
            var before = Skeleton.of(pose(rot, Map.of()), b, LOOK);
            Vector3f axis = new Vector3f(0.3f, -0.8f, 0.5f).normalize();
            rot.put(b, Skeleton.turned(before, axis, 35, LOOK));
            var after = Skeleton.of(pose(rot, Map.of()), b, LOOK);
            Vector3f tip = new Quaternionf()
                    .rotationAxis((float) Math.toRadians(35), axis)
                    .transform(new Vector3f(before.tip()).sub(before.at()))
                    .add(before.at());
            near(tip, after.tip(), b.id);
            near(before.at(), after.at(), b.id + " start");
        }
    }

    @Test
    void aBoneMovesInTheWayItIsPulled() {
        for (Bone b : Bone.values()) {
            if (b.joint()) continue;
            Map<Bone, V3> pos = new EnumMap<>(Map.of(b, new V3(1, 2, -1)));
            var before = Skeleton.of(pose(crooked(), pos), b, LOOK);
            Vector3f by = new Vector3f(2, -3, 1.5f);
            pos.put(b, Skeleton.moved(before, by));
            near(
                    new Vector3f(before.at()).add(by),
                    Skeleton.of(pose(crooked(), pos), b, LOOK).at(),
                    b.id);
        }
    }

    @Test
    void bonesHangTogether() {
        BodyPose p = pose(crooked(), Map.of(Bone.ROOT, new V3(3, -4, 2)));
        for (Pull.Grip g : Pull.Grip.values()) {
            if (g.lower == null) continue;
            var upper = Skeleton.of(p, g.bone, LOOK);
            var lower = Skeleton.of(p, g.lower, LOOK);
            near(upper.tip(), lower.at(), g + " joint");
            // the end that is pulled is on the lower bone, a little before its very end
            assertTrue(new Pull(p, g, LOOK).end().distance(lower.tip()) < 1.2f, g + " end");
        }
        near(
                Skeleton.of(p, Bone.BODY, LOOK).tip(),
                Skeleton.of(p, Bone.CHEST, LOOK).at(),
                "spine");
    }

    @Test
    void theMouseFindsTheBoneItPointsAt() {
        BodyPose p = pose(Map.of(Bone.RIGHT_ARM, new V3(-90, 0, 0)), Map.of()); // straight ahead
        Vector3f into = new Vector3f(0, 0, 1);
        assertEquals(Bone.HEAD, first(p, new Vector3f(0, -4, -50), into));
        assertEquals(Bone.CHEST, first(p, new Vector3f(0, 3, -50), into));
        assertEquals(Bone.LEFT_SHIN, first(p, new Vector3f(2, 20, -50), into));
        assertEquals(Bone.RIGHT_FOREARM, first(p, new Vector3f(-6, 2, -50), into), "the hand is in front");
        assertEquals(null, first(p, new Vector3f(20, 2, -50), into));
    }

    private static Bone first(BodyPose p, Vector3f from, Vector3f way) {
        Bone best = null;
        float near = Float.POSITIVE_INFINITY;
        for (Bone b : Bone.values()) {
            float far = Skeleton.hit(Skeleton.of(p, b, new Vector3f()), from, way);
            if (far >= near) continue;
            near = far;
            best = b;
        }
        return best;
    }

    @Test
    void smoothKeysRunThroughWithoutStopping() {
        AnimDef walk = keys(true, 0, 0, 10, 30, 20, 60, 30, 0, 40, 0);
        double before = x(walk, 10) - x(walk, 9.5), after = x(walk, 10.5) - x(walk, 10);
        assertEquals(before, after, 0.05);
        assertTrue(before > 0.8, "it does not stop at the key: " + before);
        for (double t = 0; t <= 40; t += 0.5) assertTrue(x(walk, t) <= 60.0001 && x(walk, t) >= -0.0001, "at " + t);
        assertEquals(60, x(walk, 20), 1e-6);
    }

    @Test
    void aLoopGoesOnOverItsEnd() {
        AnimDef turn = keys(true, 0, 0, 10, 10, 30, -10, 40, 0);
        assertEquals(x(turn, 40) - x(turn, 39.5), x(turn, 0.5) - x(turn, 0), 0.05);
        assertTrue(x(turn, 0.5) > 0.2);
        AnimDef once = keys(false, 0, 0, 10, 10, 30, -10, 40, 0);
        assertTrue(x(once, 0.5) < 0.1, "without a loop it starts slowly");
    }

    private static double x(AnimDef a, double t) {
        return BodyPose.sample(a, Bone.HEAD, AnimDef.Key::rot, t).x();
    }

    private static AnimDef keys(boolean loop, int... tv) {
        Easing smooth = new Easing(Easing.Kind.SMOOTH, "");
        List<AnimDef.Key> out = new ArrayList<>();
        for (int i = 0; i < tv.length; i += 2)
            out.add(new AnimDef.Key(tv[i], smooth, Map.of(Bone.HEAD, new V3(tv[i + 1], 0, 0)), Map.of(), Map.of()));
        return new AnimDef(40, loop, true, 0, out, List.of());
    }
}
