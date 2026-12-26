package dev.mce.client.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class AnswerCardsTest {
    /** A card and the room under it. */
    private static final float STEP = AnswerCards.STEP;

    private static float[] rows(float lowest, float[]... boxes) {
        AnswerCards.apart(boxes, lowest);
        float[] out = new float[boxes.length];
        for (int i = 0; i < out.length; i++) out[i] = boxes[i][1];
        return out;
    }

    private static float[] at(float x, float y) {
        return new float[] {x, y, 100};
    }

    @Test
    void answersOfOnePlaceKeepTheirOrder() {
        assertArrayEquals(
                new float[] {100, 100 + STEP, 100 + 2 * STEP}, rows(300, at(50, 100), at(50, 100), at(60, 100)));
        // no room below: the lowest stays, the others go up, still 1, 2, 3
        assertArrayEquals(
                new float[] {300 - 2 * STEP, 300 - STEP, 300}, rows(300, at(50, 300), at(50, 300), at(50, 300)));
    }

    @Test
    void placesNextToEachOtherAreLeftAlone() {
        assertArrayEquals(new float[] {100, 100}, rows(300, at(50, 100), at(200, 100)));
        // the second is higher, so it goes first
        assertArrayEquals(new float[] {100 + STEP, 100}, rows(300, at(50, 110), at(50, 100)));
    }
}
