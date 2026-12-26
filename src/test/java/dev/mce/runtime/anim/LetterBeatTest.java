package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LetterBeatTest {
    @Test
    void oneInATickHoweverFastTheyCome() {
        LetterBeat b = new LetterBeat("abcdefgh");
        StringBuilder heard = new StringBuilder();
        for (int i = 1; i <= 4; i++) heard.append(b.tick(i * 2));
        assertEquals("aceg", heard.toString());
    }

    @Test
    void spacesMarksAndPausesAreSilent() {
        LetterBeat b = new LetterBeat("a, - b");
        assertEquals('a', b.tick(1));
        for (int n = 2; n <= 5; n++) assertEquals(0, b.tick(n));
        assertEquals('b', b.tick(6));
        for (int i = 0; i < 5; i++) assertEquals(0, b.tick(6));
    }

    @Test
    void aWordBeginsLouder() {
        LetterBeat b = new LetterBeat("ab cd");
        boolean[] first = new boolean[5];
        for (int i = 0; i < 5; i++) first[i] = b.tick(i + 1) != 0 && b.first();
        assertArrayEquals(new boolean[] {true, false, false, true, false}, first);
    }

    @Test
    void everyLetterHasAHeightTheGameCanPlay() {
        for (char c : "abcxyzабвіїєЯ09".toCharArray()) {
            float p = LetterBeat.pitch(c);
            assertTrue(p >= 0.5f && p <= 2f, "" + c + p);
        }
    }
}
