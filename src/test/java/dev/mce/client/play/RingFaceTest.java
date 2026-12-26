package dev.mce.client.play;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class RingFaceTest {
    private static RingFace ring() {
        boolean[][] bar = new boolean[7][3], dot = new boolean[7][3];
        for (boolean[] row : bar) Arrays.fill(row, true);
        dot[3][1] = true;
        int[] light = new int[2 * RingFace.RADIUS];
        Arrays.fill(light, 0x808010);
        return new RingFace(48, List.<boolean[][]>of(bar, dot), -100, 0, new RingFace.Shade(1, light), 5);
    }

    private static double bright(int[] dots) {
        return Arrays.stream(dots)
                .mapToDouble(c -> (c >> 16 & 255) + (c >> 8 & 255) + (c & 255))
                .average()
                .orElse(0);
    }

    @Test
    void aWholeTurnBringsTheSamePicture() {
        RingFace r = ring();
        int[] first = r.paint(0, 1);
        assertEquals(48 * 2 * RingFace.RADIUS, first.length);
        assertTrue(Arrays.stream(first).allMatch(c -> c >>> 24 == 255));
        assertArrayEquals(first, r.paint(2, 1));
        assertArrayEquals(first, r.paint(-2, 1));
    }

    @Test
    void theRingInTheHandIsBrighter() {
        RingFace r = ring();
        assertTrue(bright(r.paint(0, 1.5f)) > bright(r.paint(0, 1)) * 1.2);
    }
}
