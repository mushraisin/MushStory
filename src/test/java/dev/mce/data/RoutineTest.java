package dev.mce.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Errand;
import dev.mce.data.model.Routine;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RoutineTest {
    @Test
    void timeNobodySawGoesOn() {
        int[] took = {100, 200, 300};
        assertEquals(0, Routine.after(took, 0, 99));
        assertEquals(1, Routine.after(took, 0, 100));
        assertEquals(2, Routine.after(took, 1, 250));
        assertEquals(0, Routine.after(took, 2, 300));
        assertEquals(1, Routine.after(took, 1, 600L * 100000 + 5));
        assertEquals(0, Routine.after(new int[] {0}, 0, 5000));
    }

    @Test
    void hoursMayGoOverMidnight() {
        var step = new Errand.Step(
                Errand.How.GO, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), List.of());
        var night = new Routine(Optional.empty(), List.of(step), 1, Optional.of(20.0), Optional.of(5.0));
        assertTrue(night.at(23));
        assertTrue(night.at(3));
        assertFalse(night.at(12));
        assertFalse(new Routine(Optional.empty(), List.of(), 1, Optional.empty(), Optional.empty()).at(12));
        assertTrue(new Routine(Optional.empty(), List.of(step), 1, Optional.empty(), Optional.empty()).at(12));
    }
}
