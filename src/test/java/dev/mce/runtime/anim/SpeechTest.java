package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.*;

import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.Enums.Mood;
import org.junit.jupiter.api.Test;

class SpeechTest {
    private static BodyPose said(String text, Mood mood, double ticks) {
        BodyPose out = new BodyPose();
        Speech.apply(out, text, mood, ticks, 1, 1);
        return out;
    }

    @Test
    void theMouthFollowsTheSyllables() {
        assertEquals(0, Speech.mouth("ммммм", 1, 1).x, "m is said with the lips together");
        assertTrue(Speech.mouth("мама", 1, 1).x > 0.9);
        assertTrue(Speech.mouth("кого", 1, 1).z < -0.8, "o is narrow");
        assertEquals(0, Speech.mouth("ма. . . ", 5, 1).x, "nothing is said");
        assertTrue(Speech.mouth("Так", 3, 1) == null, "the text is over");
    }

    @Test
    void theMouthDoesNotTremble() {
        String text = "Ми підемо до старого млина";
        int changes = 0;
        for (int t = 1; t < 30; t++)
            if (!Speech.mouth(text, t, Speech.PACE).equals(Speech.mouth(text, t - 1, Speech.PACE))) changes++;
        assertTrue(changes <= 30 / Speech.BEAT, "changes: " + changes);
    }

    @Test
    void theMoodStaysAfterTheWords() {
        assertTrue(said("Так.", Mood.HAPPY, 60).face(Face.MOUTH).y > 0.3);
        assertTrue(said("Так.", Mood.ANGRY, 60).face(Face.BROWS).z > 0.5);
        assertTrue(said("Справді?", Mood.NEUTRAL, 60).face(Face.BROWS).x > 0.5, "a question lifts a brow");
        assertEquals(0, said("Так.", Mood.NEUTRAL, 60).face(Face.BROWS).length());
    }

    @Test
    void aLongLineIsSaidFasterToFitItsTime() {
        assertEquals(Speech.PACE, Speech.pace("Short.", 80));
        assertTrue(100 / Speech.pace("x".repeat(100), 60) < 60);
    }
}
