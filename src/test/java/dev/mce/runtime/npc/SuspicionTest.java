package dev.mce.runtime.npc;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Senses;
import org.junit.jupiter.api.Test;

class SuspicionTest {
    private static final Senses USUAL =
            Senses.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();

    private static int ticksUntil(Suspicion s, Suspicion.State want, Suspicion.Clue clue) {
        for (int i = 1; i < 2000; i++) {
            s.tick(USUAL, clue);
            if (s.state == want) return i;
        }
        return 2000;
    }

    private static Suspicion.Clue seen(double distance, boolean crouched, double light) {
        return new Suspicion.Clue(true, distance, crouched, false, light, 0);
    }

    @Test
    void nearIsNoticedSoonerThanFarAndCrouchingHelps() {
        int near = ticksUntil(new Suspicion(), Suspicion.State.SPOTTED, seen(3, false, 1));
        int far = ticksUntil(new Suspicion(), Suspicion.State.SPOTTED, seen(12, false, 1));
        int low = ticksUntil(new Suspicion(), Suspicion.State.SPOTTED, seen(12, true, 1));
        int dark = ticksUntil(new Suspicion(), Suspicion.State.SPOTTED, seen(12, true, 0));
        assertTrue(near < far && far < low && low < dark, near + " " + far + " " + low + " " + dark);
        assertTrue(near < 30, "near: " + near);
        assertTrue(ticksUntil(new Suspicion(), Suspicion.State.SPOTTED, seen(1, true, 0)) <= 5);
    }

    @Test
    void stepsOnlyMakeItWary() {
        Suspicion s = new Suspicion();
        for (int i = 0; i < 500; i++) s.tick(USUAL, new Suspicion.Clue(false, 4, false, false, 1, 0.8));
        assertEquals(Suspicion.State.WARY, s.state);
        assertEquals(
                2000,
                ticksUntil(
                        new Suspicion(), Suspicion.State.WARY, new Suspicion.Clue(false, 6.5, false, false, 1, 0.8)));
    }

    @Test
    void itCalmsDownOnceNothingIsThere() {
        Suspicion s = new Suspicion();
        ticksUntil(s, Suspicion.State.SPOTTED, seen(3, false, 1));
        int calm = ticksUntil(s, Suspicion.State.CALM, Suspicion.Clue.NONE);
        assertTrue(calm > USUAL.forget() && calm < USUAL.forget() + 40, "" + calm);
    }
}
