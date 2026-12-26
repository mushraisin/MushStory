package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Contact;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class TouchesTest {
    private static Touches.Body body(double x, double z, float yaw) {
        return new Touches.Body(new V3(x, 0, z), yaw, 0, 0, new BodyPose());
    }

    private static double gap(V3 a, V3 b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }

    private static void touch(Map<String, Touches.Body> who, Contact.Hand hand, Contact at, boolean mutual, float w) {
        var t = new TrackKey.Touch(0, "a", hand, Optional.of("b"), at, Optional.empty(), V3.ZERO, mutual, 40, 8);
        Touches.apply(List.of(new SceneTimeline.Touching(t, w)), who);
    }

    @Test
    void thePalmLandsOnPointsWithinReach() {
        for (boolean right : new boolean[] {true, false}) {
            for (float[] p : new float[][] {{-5, 3, -8}, {-1, 4, -6}, {1, 6, -5}, {-7, 8, 2}, {-4, -3, -5}}) {
                BodyPose pose = new BodyPose();
                Vector3f target = new Vector3f(right ? p[0] : -p[0], p[1], p[2]);
                Reach.to(pose, right, target, 1);
                assertTrue(
                        Reach.palm(pose, right).distance(target) < 0.15f,
                        "palm " + Reach.palm(pose, right) + " target " + target);
            }
        }
    }

    @Test
    void anUntouchedArmStaysAsItWas() {
        BodyPose pose = new BodyPose();
        Vector3f before = Reach.palm(pose, true);
        Reach.to(pose, true, new Vector3f(0, 3, -8), 0);
        assertEquals(0, before.distance(Reach.palm(pose, true)), 1e-4);
    }

    @Test
    void handsMeetInAHandshakeWhicheverWayTheyStand() {
        for (float turn : new float[] {0, 90, 200}) {
            double a = Math.toRadians(turn);
            var one = body(0, 0, turn);
            var two = body(0.9 * Math.cos(a), 0.9 * Math.sin(a), turn + 180);
            touch(Map.of("a", one, "b", two), Contact.Hand.RIGHT, Contact.RIGHT_HAND, true, 1);
            V3 p = one.toScene(Reach.palm(one.pose(), true)), q = two.toScene(Reach.palm(two.pose(), true));
            assertTrue(gap(p, q) < 0.02, "gap " + gap(p, q));
            assertTrue(p.y() > 0.8 && p.y() < 1.3, "hands at " + p.y());
        }
    }

    @Test
    void aHandOnAShoulder() {
        var one = body(0, 0, 0);
        var two = body(0.5, 0, 180);
        touch(Map.of("a", one, "b", two), Contact.Hand.RIGHT, Contact.LEFT_SHOULDER, false, 1);
        V3 p = one.toScene(Reach.palm(one.pose(), true));
        V3 to = two.toScene(Reach.point(two.pose(), Contact.LEFT_SHOULDER, true, 0, 0));
        assertTrue(gap(p, to) < 0.05, p + " " + to);
    }
}
