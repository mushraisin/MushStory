package dev.mce.runtime.story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Action;
import dev.mce.data.model.Enums.LockLook;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CodeLocksTest {
    private static LockLook look(String answer, LockLook wanted) {
        var lock = new Action.Code("t", answer, 0, Optional.ofNullable(wanted), List.of(), List.of());
        return CodeLocks.look(lock, CodeLocks.signs(answer));
    }

    @Test
    void thePlayerGetsWholeAlphabetsNotTheLettersOfTheAnswer() {
        assertEquals("0123456789", CodeLocks.signs("3710"));
        String word = CodeLocks.signs(" сонце ");
        assertEquals(33, word.length());
        assertTrue(word.contains("Ґ") && !word.contains("0"));
        assertTrue(CodeLocks.signs("Room 7").startsWith("0123456789ABC"));
        assertTrue(CodeLocks.signs("Room 7").endsWith("Z "));
    }

    @Test
    void whatTheAnswerDoesNotFitOnIsReplaced() {
        assertEquals(LockLook.RINGS, look("3710", null));
        assertEquals(LockLook.ABACUS, look("650321", LockLook.ABACUS));
        assertEquals(LockLook.RINGS, look("6503217", LockLook.ABACUS));
        assertEquals(LockLook.RINGS, look("корабель", LockLook.ABACUS));
        assertEquals(LockLook.TYPEWRITER, look("під старою вербою", LockLook.RINGS));
        assertEquals(LockLook.TYPEWRITER, look("7", LockLook.TYPEWRITER));
    }
}
