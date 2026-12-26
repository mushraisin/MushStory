package dev.mce.runtime.play;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** By day one waits at a camp for the evening, in the dark one sleeps (D177). */
class CampSunTest {
    @Test
    void theUsualCamp() {
        assertTrue(CampRun.sun(7, 7, 22), "the morning");
        assertTrue(CampRun.sun(12, 7, 22), "noon");
        assertTrue(CampRun.sun(18, 7, 22), "the sun is still there");
        assertFalse(CampRun.sun(20, 7, 22), "dark, though its night begins at ten");
        assertFalse(CampRun.sun(23, 7, 22));
        assertFalse(CampRun.sun(3, 7, 22));
    }

    @Test
    void aRestInTheAfternoon() {
        assertTrue(CampRun.sun(10, 7, 14));
        assertFalse(CampRun.sun(14.5, 7, 14), "its night has begun by the light of the day");
    }
}
