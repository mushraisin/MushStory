package dev.mce.runtime.dialogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Gesture;
import org.junit.jupiter.api.Test;

class HeadMovesTest {
    private final HeadMoves moves = new HeadMoves();
    private float nod, shake, away;

    private void move(
            int ticks, java.util.function.IntToDoubleFunction yaw, java.util.function.IntToDoubleFunction pitch) {
        for (int i = 0; i < ticks; i++) {
            moves.tick((float) yaw.applyAsDouble(i), (float) pitch.applyAsDouble(i), 0);
            nod = Math.max(nod, moves.part(Gesture.NOD));
            shake = Math.max(shake, moves.part(Gesture.SHAKE));
            away = Math.max(away, moves.part(Gesture.AWAY));
        }
    }

    @Test
    void downAndUpIsYes() {
        move(24, i -> 0, i -> 12 * Math.sin(i * 0.6));
        assertEquals(1, nod);
        assertEquals(0, shake);
    }

    @Test
    void toBothSidesIsNo() {
        move(24, i -> 175 + 20 * Math.sin(i * 0.6), i -> 2 * Math.sin(i * 0.6)); // over the edge of 180
        assertEquals(1, shake);
        assertEquals(0, nod);
    }

    @Test
    void aGlanceDownIsNothingYet() {
        move(60, i -> 0, i -> i < 6 ? i * 5 : 30);
        assertTrue(nod < 0.5f, "one swing: " + nod);
        assertEquals(0, moves.part(Gesture.NOD), "and it is forgotten");
    }

    @Test
    void lookingAroundIsNoAnswer() {
        move(80, i -> i * 0.5, i -> 5 * Math.sin(i * 0.05));
        assertTrue(nod < 1 && shake < 1);
        assertEquals(0, away);
    }

    @Test
    void lookingAwayTakesAWhile() {
        move(15, i -> 90, i -> 0);
        assertTrue(away > 0.4f && away < 1, "not yet: " + away);
        move(15, i -> 90, i -> 0);
        assertEquals(1, away);
    }
}
