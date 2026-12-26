package dev.mce.runtime.dialogue;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PickedAnswersTest {
    @Test
    void answersSurviveSavingAndAreForgottenPerStory() {
        UUID player = UUID.randomUUID();
        PickedAnswers a = new PickedAnswers();
        a.add(player, "bell:orest#ask#1");
        a.add(player, "bells:other#ask#0");
        assertTrue(a.takeDirty());
        a.add(player, "bells:other#ask#0");
        assertFalse(a.takeDirty(), "nothing new");

        PickedAnswers loaded = new PickedAnswers();
        loaded.load(a.save());
        assertTrue(loaded.has(player, "bell:orest#ask#1"));
        loaded.forget(player, "bell");
        assertTrue(loaded.takeDirty());
        assertFalse(loaded.has(player, "bell:orest#ask#1"));
        assertTrue(loaded.has(player, "bells:other#ask#0"), "another story keeps its answers");
    }
}
