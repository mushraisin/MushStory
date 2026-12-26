package dev.mce.client.play;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class RubbingTest {
    private static final int W = 236, H = 268, SIZE = Rubbing.size(W, H);
    private static final Rubbing.Writer NONE = room -> List.of(), WORD = room -> List.<boolean[][]>of(word(30));

    /** A bar of letters: every second column. */
    private static boolean[][] word(int wide) {
        boolean[][] out = new boolean[10][wide];
        for (int y = 2; y < 9; y++) for (int x = 0; x < wide; x += 2) out[y][x] = true;
        return out;
    }

    private static int[] block() {
        int[] out = new int[SIZE * SIZE];
        Arrays.fill(out, 0xFF806040);
        return out;
    }

    private static int light(int c) {
        return (c >> 16 & 255) + (c >> 8 & 255) + (c & 255);
    }

    private static void rubAll(Rubbing r) {
        for (int y = 0; y < H; y += 9) r.rub(0, y, W, y);
    }

    @Test
    void nothingIsSeenBeforeTheCharcoal() {
        assertEquals(0, new Rubbing(W, H, SIZE, block(), WORD, 1).shown());
        assertEquals(0, new Rubbing(W, H, SIZE, block(), NONE, 1).shown());
    }

    @Test
    void whatIsRubbedComesOutWhereItWasRubbed() {
        Rubbing r = new Rubbing(W, H, SIZE, block(), NONE, 1);
        for (int y = 0; y < H / 2; y += 9) r.rub(0, y, W, y);
        assertTrue(r.shown() > 0.3 && r.shown() < 0.7, "" + r.shown());
        rubAll(r);
        assertTrue(r.shown() > 0.95, "" + r.shown());
    }

    @Test
    void theRestComesByItself() {
        for (var words : List.of(WORD, NONE)) {
            Rubbing r = new Rubbing(W, H, SIZE, block(), words, 1);
            r.finish(1);
            assertEquals(1, r.shown());
        }
    }

    @Test
    void wordsStayLightInTheCharcoal() {
        Rubbing with = new Rubbing(W, H, SIZE, block(), WORD, 1), without = new Rubbing(W, H, SIZE, block(), NONE, 1);
        with.finish(1);
        without.finish(1);
        int more = 0;
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) if (light(with.color(x, y)) > light(without.color(x, y)) + 150) more++;
        assertTrue(more > 300, "" + more);
    }

    @Test
    void aThinSideAndMuchTextStayOnThePaper() {
        int[] line = new int[SIZE * SIZE];
        Arrays.fill(line, SIZE * (SIZE / 2 - 5), SIZE * (SIZE / 2 + 5), 0xFF806040);
        for (int[] side : List.of(line, block(), new int[SIZE * SIZE])) {
            Rubbing r = new Rubbing(W, H, SIZE, side, room -> java.util.Collections.nCopies(30, word(room)), 1);
            r.finish(1);
            assertEquals(1, r.shown());
        }
    }
}
