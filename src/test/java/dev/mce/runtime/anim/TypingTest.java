package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.runtime.anim.Typing.Mark;
import java.util.List;
import org.junit.jupiter.api.Test;

class TypingTest {
    /** Words begin at 0, 4 and 8; one letter a tick. */
    private static Typing typing(Mark... marks) {
        return new Typing("one two six", 1, List.of(marks));
    }

    @Test
    void stopsBeforeAWordAndGoesOn() {
        Typing t = typing(new Mark(1, 10), new Mark(2, 0));
        assertEquals(4, t.letters(4));
        assertEquals(4, t.letters(13));
        assertTrue(t.silent(9));
        assertFalse(t.silent(14));
        assertEquals(5, t.letters(15));
        assertEquals(1, t.passed(5));
        assertEquals(2, t.passed(18));
        assertEquals(18, t.when(1));
        assertEquals(21, t.end());
        assertEquals(11, t.letters(100));
    }

    @Test
    void afterTheLastWordComesWhatIsLeft() {
        Typing t = typing(new Mark(7, 5));
        assertEquals(0, t.passed(10));
        assertEquals(1, t.passed(11));
        assertEquals(16, t.end());
    }

    @Test
    void whatIsAtTheSamePlaceWaitsForThePauseBefore() {
        Typing t = typing(new Mark(1, 10), new Mark(1, 0));
        assertEquals(1, t.passed(6));
        assertEquals(2, t.passed(14));
    }

    @Test
    void wordsBeginAfterSpaces() {
        assertEquals(List.of(1, 6, 10), Typing.words(" one \ntwo six "));
        assertEquals(List.of(), Typing.words("  "));
    }

    @Test
    void waitsUntilItMayGoOn() {
        Typing t = typing(new Mark(1, Typing.UNTIL), new Mark(2, Typing.UNTIL));
        assertTrue(t.holds());
        assertEquals(4, t.letters(500));
        assertEquals(1, t.passed(500));
        assertEquals(4, t.stops());
        t.goOn(0, 50);
        assertEquals(4, t.letters(50));
        assertEquals(6, t.letters(52));
        assertEquals(8, t.letters(500));
        t.goOn(1, 52); // done before the words came so far
        assertFalse(t.holds());
        assertEquals(57, t.end());
    }
}
