package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class GizmoTest {
    /** Looks along +z, ten units of the screen for a pixel, the middle at 100, 100. */
    private static final Sight FRONT = new Sight() {
        @Override
        public float[] spot(Vector3f m) {
            return new float[] {100 + m.x * 10, 100 + m.y * 10};
        }

        @Override
        public Vector3f from(double mx, double my) {
            return new Vector3f((float) (mx - 100) / 10, (float) (my - 100) / 10, -50);
        }

        @Override
        public Vector3f way(double mx, double my) {
            return new Vector3f(0, 0, 1);
        }
    };

    private static final Vector3f[] AXES = {new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1)};

    @Test
    void ringsFollowTheMouse() {
        Gizmo g = new Gizmo(FRONT, new Vector3f(), AXES, true);
        assertEquals(10, FRONT.scale(new Vector3f()), 1e-3);
        assertEquals(2, g.over(100 + 34 * 0.7071, 100 + 34 * 0.7071), "the ring that faces the eye");
        assertEquals(90, g.turned(2, 134, 100, 100, 134), 0.5);
        assertEquals(-90, g.turned(Gizmo.FREE, 100, 134, 134, 100), 0.5);
        // from its edge the ring of x is an upright line: up and down turns it
        float down = g.turned(0, 100, 100, 100, 112);
        assertEquals(Math.toDegrees(12.0 / 34), Math.abs(down), 2);
        assertEquals(-down, g.turned(0, 100, 100, 100, 88), 1);
    }

    @Test
    void arrowsKeepToTheirAxis() {
        Gizmo g = new Gizmo(FRONT, new Vector3f(1, 0, 0), AXES, false);
        assertEquals(0, g.over(110 + 25, 100));
        assertEquals(1, g.over(110, 125));
        assertEquals(Gizmo.FREE, g.over(111, 101));
        assertEquals(Gizmo.NONE, g.over(150, 150));
        Vector3f by = g.moved(0, 130, 100, 150, 140);
        assertTrue(by.distance(2, 0, 0) < 1e-3, "" + by);
        by = g.moved(Gizmo.FREE, 130, 100, 150, 140);
        assertTrue(by.distance(2, 4, 0) < 1e-3, "" + by);
        assertTrue(g.moved(2, 130, 100, 150, 140).length() < 1e-3, "an axis into the picture cannot be pulled");
    }
}
