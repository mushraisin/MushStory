package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** D164: one movement goes over into another without a jump, whatever they are and whenever the next one comes. */
class PassingTest {
    private static final String[] ALL = {
        "hand_neck", "cross_arms", "hands_behind_head", "idle_lean", "lean_table", "sit_chair", "wave", "cover_ears", "breathe"
    };
    private static final Bone[] SEEN = {
        Bone.HEAD, Bone.RIGHT_FOREARM, Bone.LEFT_FOREARM, Bone.RIGHT_SHIN, Bone.LEFT_SHIN
    };

    private static List<Vector3f> body(PlayList plays, double now) {
        BodyPose p = new BodyPose();
        plays.pose(p, now);
        List<Vector3f> out = new ArrayList<>();
        for (Bone b : SEEN) out.add(Skeleton.of(p, b, new Vector3f()).tip());
        return out;
    }

    private static double far(List<Vector3f> a, List<Vector3f> b) {
        double most = 0;
        for (int i = 0; i < a.size(); i++) most = Math.max(most, a.get(i).distance(b.get(i)));
        return most;
    }

    @Test
    void nothingJumps() throws IOException {
        for (String from : ALL)
            for (String to : ALL)
                for (int at : new int[] {3, 9, 40}) {
                    PlayList plays = new PlayList();
                    plays.start(new Play(TouchTest.ready(from), 0, true, 1));
                    plays.start(new Play(TouchTest.ready(to), at, true, 1));
                    List<Vector3f> was = body(plays, at - 1.0 / 16);
                    // a pixel in a sixteenth of a tick would be a leap: nobody moves a hand like that
                    for (double t = at; t < at + 6; t += 1.0 / 16) {
                        List<Vector3f> now = body(plays, t);
                        double step = far(was, now);
                        assertTrue(step < 0.55, from + " > " + to + " at " + at + ": " + step + " @" + (t - at));
                        was = now;
                    }
                }
    }

    /** The mission of 2026-12-24: a hand on the neck that is taken there again and again made the whole body twitch. */
    @Test
    void theSameAgainAndAgainDoesNotTwitch() throws IOException {
        AnimDef def = TouchTest.ready("hand_neck");
        PlayList plays = new PlayList();
        plays.start(new Play(def, 0, true, 1));
        for (int again = 60; again < 100; again += 4) plays.start(new Play(def, again, true, 1));
        List<Vector3f> was = body(plays, 59);
        for (double t = 59.25; t < 110; t += 0.25) {
            List<Vector3f> now = body(plays, t);
            assertTrue(far(was, now) < 1.6, "@" + t + ": " + far(was, now));
            was = now;
        }
    }
}
