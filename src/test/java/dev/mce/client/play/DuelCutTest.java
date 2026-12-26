package dev.mce.client.play;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DuelCutTest {
    private static float area(List<float[]> p) {
        float sum = 0;
        for (int i = 0; i < p.size(); i++) {
            float[] a = p.get(i), b = p.get((i + 1) % p.size());
            sum += a[0] * b[1] - b[0] * a[1];
        }
        return Math.abs(sum) / 2;
    }

    @Test
    void theTwoHalvesAreTheWholeScreen() {
        for (int turn = 0; turn < 360; turn += 7) {
            float a = (float) Math.toRadians(turn), nx = (float) Math.cos(a), ny = (float) Math.sin(a);
            var one = DuelCut.half(640, 360, 320, 170, nx, ny);
            var other = DuelCut.half(640, 360, 320, 170, -nx, -ny);
            assertTrue(one.size() >= 3 && other.size() >= 3, "turned by " + turn);
            assertEquals(640 * 360, area(one) + area(other), 2, "turned by " + turn);
        }
    }
}
