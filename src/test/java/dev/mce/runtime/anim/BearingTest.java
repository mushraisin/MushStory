package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Somebody bent stays bent while they nod or look sad (D253). */
class BearingTest {
    private static double back(Bearing bearing, String over, int at) throws Exception {
        BodyPose p = new BodyPose();
        AnimDef old = TouchTest.ready("idle_old");
        p.add(old, 0, 1);
        p.bearing(bearing);
        PlayList.stack(p, List.of(new Play(TouchTest.ready(over), 0)), at);
        return p.turned(Bone.CHEST).x() + p.turned(Bone.BODY).x();
    }

    @Test
    void aNodDoesNotStraightenTheBack() throws Exception {
        BodyPose p = new BodyPose();
        p.add(TouchTest.ready("idle_old"), 0, 1);
        double bent = p.turned(Bone.CHEST).x() + p.turned(Bone.BODY).x();
        assertTrue(Math.abs(bent) > 10, "stands straight: " + bent);
        for (String move : new String[] {"talk_nod", "talk_shift", "talk_self", "face_sad"})
            for (int t = 2; t < 30; t += 4) assertEquals(bent, back(Bearing.OWN, move, t), 9, move + " at " + t);
    }

    @Test
    void aFaceLeavesThePoseBeforeIt() throws Exception {
        BodyPose alone = new BodyPose(), with = new BodyPose();
        Play arms = new Play(TouchTest.ready("cross_arms"), 0, true, 1);
        PlayList.stack(alone, List.of(arms), 80);
        PlayList.stack(with, List.of(arms, new Play(TouchTest.ready("face_sad"), 40, true, 1)), 80);
        assertEquals(alone.turned(Bone.RIGHT_ARM).x(), with.turned(Bone.RIGHT_ARM).x(), 0.1);
        assertTrue(with.hasFace());
    }
}
