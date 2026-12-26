package dev.mce.client.effect;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class EffectPainterTest {
    /** What flies right before the eye does not cover the picture; sparks in a hand and smoke stay. */
    @Test
    void smallOnesBeforeTheEyeGoOut() {
        assertEquals(0, EffectPainter.seen(0.12f, 0.2f), 1e-6);
        assertEquals(1, EffectPainter.seen(0.12f, 3));
        assertEquals(1, EffectPainter.seen(0.1f, 0.8f));
        assertTrue(EffectPainter.seen(0.05f, 0.7f) > 0.8f);
        assertEquals(1, EffectPainter.seen(1.5f, 0.5f));
    }
}
