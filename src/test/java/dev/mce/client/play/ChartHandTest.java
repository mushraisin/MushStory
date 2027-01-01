package dev.mce.client.play;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.function.UnaryOperator;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** The map goes with the mouse without a jump, over any land (D241). */
class ChartHandTest {
    private static final int W = 640, H = 360, SIZE = 512, STEP = 2;
    private static final float DT = 1 / 60f;

    /** Hills with cliffs and trees; the lowest ground is another one in each part, as in a real world. */
    private static ChartLand land(int x0, int z0) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (var to = new DeflaterOutputStream(out)) {
            for (int j = 0; j < SIZE / STEP; j++)
                for (int i = 0; i < SIZE / STEP; i++) {
                    int x = x0 + i * STEP, z = z0 + j * STEP;
                    int y = 70 + (int) (x * 0.05) + (int) (25 * Math.sin(x / 40.0) * Math.cos(z / 30.0)) + (x / 16 % 3 == 0 ? 14 : 0);
                    boolean tree = Math.floorMod(x * 7 + z * 3, 11) < 4;
                    to.write(new byte[] {(byte) (y >> 8), (byte) y, (byte) (tree ? 7 : 1), (byte) (tree ? -9 : 0)});
                }
        }
        return new ChartLand(Base64.getEncoder().encodeToString(out.toByteArray()), x0, z0, STEP, SIZE, false);
    }

    private static ChartStage stage(ChartLand l) {
        ChartStage s = new ChartStage("mist");
        s.land = l;
        s.focus = new Vec3(128, 20, 128);
        s.away = 230;
        s.aim(W, H);
        return s;
    }

    @Test
    void theHeldPointStaysUnderTheMouse() throws Exception {
        for (float tilt : new float[] {30, 52, 80}) {
            ChartLand one = land(0, 0), two = land(96, 32);
            ChartStage s = stage(one);
            s.tilt = tilt;
            s.turn = 33;
            ChartHand h = new ChartHand(s);
            h.level();
            s.aim(W, H);
            double mx = 300, my = 230;
            h.take(mx, my);
            Vec3 was = s.focus, held = null;
            double fast = 0;
            for (int i = 0; i < 120; i++) {
                mx += 1.7 * Math.sin(i / 20.0);
                my += 0.6 * Math.cos(i / 15.0);
                h.to(mx, my);
                if (i == 60) { // the next part of the land has come
                    Vec3 before = s.focus;
                    s.focus = two.from(s.focus, one);
                    h.over(one, two);
                    held = two.from(held, one);
                    was = two.from(was, one);
                    s.land = two;
                    assertEquals(0, one.from(s.focus, two).distanceTo(before), 1e-3);
                }
                h.step(W, H, DT, UnaryOperator.identity());
                if (held == null) held = point(s, mx, my, h);
                Vec3 at = s.seen(held);
                assertEquals(mx, at.x, 0.1, "step " + i + " at " + tilt);
                assertEquals(my, at.y, 0.1, "step " + i + " at " + tilt);
                double now = s.focus.subtract(was).length();
                if (i > 0) assertTrue(Math.abs(now - fast) < 0.6, "a jump at step " + i + ": " + fast + " " + now);
                fast = now;
                was = s.focus;
            }
        }
    }

    /** What is held, seen from the first picture. */
    private static Vec3 point(ChartStage s, double mx, double my, ChartHand h) {
        Vec3 w = s.way(mx, my), eye = s.eye();
        return eye.add(w.scale((eye.y - h.heldHeight()) / -w.y));
    }

    @Test
    void aLetGoMapComesToRestAndTheWheelIsEven() throws Exception {
        ChartStage s = stage(land(0, 0));
        ChartHand h = new ChartHand(s);
        h.level();
        h.take(320, 200);
        for (int i = 1; i <= 20; i++) {
            h.to(320 + 5 * i, 200);
            h.step(W, H, DT, UnaryOperator.identity());
        }
        h.let();
        double before = Double.MAX_VALUE;
        for (int i = 0; i < 180; i++) {
            Vec3 was = s.focus;
            h.step(W, H, DT, UnaryOperator.identity());
            double far = s.focus.subtract(was).horizontalDistance();
            assertTrue(far <= before + 1e-6);
            before = far;
        }
        assertTrue(before < 0.001);
        float away = s.away;
        h.zoomed(1);
        h.step(W, H, DT, UnaryOperator.identity());
        assertTrue(s.away < away && s.away > away * 0.95, "no jump of the wheel");
        for (int i = 0; i < 120; i++) h.step(W, H, DT, UnaryOperator.identity());
        assertEquals(away * 0.88, s.away, 0.1);
    }

    @Test
    void theEdgeOfTheKnownLandHolds() throws Exception {
        ChartStage s = stage(land(0, 0));
        ChartHand h = new ChartHand(s);
        h.take(320, 200);
        for (int i = 1; i <= 200; i++) {
            h.to(320 + 10 * i, 200);
            h.step(W, H, DT, f -> new Vec3(Math.max(100, f.x), f.y, f.z));
            assertTrue(s.focus.x >= 100);
        }
        assertEquals(100, s.focus.x, 1e-6);
    }
}
