package dev.mce.client.play;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StageTest {
    @Test
    void theSizeOfTheInterfaceDoesNotCutThePicture() {
        for (int gui = 1; gui <= 4; gui++) {
            Stage s = Stage.of(1920, 1080, gui);
            assertEquals(640, s.wide());
            assertEquals(360, s.high());
            assertEquals(3, s.scale() * gui, 1e-6); // dots of the screen for one of the picture
        }
    }

    @Test
    void atLeastTheMiddleIsSeenOnEveryScreen() {
        int[][] screens = {{1280, 720}, {2560, 1440}, {3440, 1440}, {3840, 2160}, {1366, 768}, {1280, 1024}};
        for (int[] one : screens) {
            Stage s = Stage.of(one[0], one[1], 2);
            assertTrue(s.wide() >= Stage.LEAST_WIDE && s.high() >= Stage.LEAST_HIGH, one[0] + "x" + one[1]);
        }
        assertEquals(1, Stage.of(400, 300, 1).scale());
    }

    @Test
    void theEndsOfThePictureAreNotSeen() {
        int[][] screens = {{3440, 1369}, {1200, 700}, {960, 540}, {1919, 720}, {1279, 719}, {2560, 1369}};
        for (int[] one : screens) {
            Stage s = Stage.of(one[0], one[1], 2);
            assertTrue(s.wide() <= Stage.WIDE && s.high() <= Stage.HIGH, one[0] + "x" + one[1] + ": " + s);
            assertTrue(s.high() >= Stage.LEAST_HIGH, one[0] + "x" + one[1] + ": " + s);
        }
    }

    @Test
    void theMouseIsWhereThePictureIs() {
        Stage s = Stage.of(1920, 1080, 4);
        assertEquals(320, s.of(240), 1e-6);
    }
}
