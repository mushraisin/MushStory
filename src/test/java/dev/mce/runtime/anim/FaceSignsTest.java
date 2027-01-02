package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.Enums.Mood;
import org.junit.jupiter.api.Test;

/** Tears, a blush and sweat as a mood puts them on a face (D264). */
class FaceSignsTest {
    private static BodyPose said(Mood mood, double ticks) {
        BodyPose out = new BodyPose();
        Speech.apply(out, "Так.", mood, ticks, Speech.PACE, 1);
        return out;
    }

    @Test
    void cryingHasTearsAndADryMoodHasNone() {
        assertTrue(said(Mood.CRYING, 60).face(Face.TEARS).y > 0.5);
        assertTrue(said(Mood.TEARFUL, 60).face(Face.TEARS).x > 0.9, "the eyes are wet before anything runs");
        assertTrue(said(Mood.TEARFUL, 60).face(Face.TEARS).y < 0.2);
        assertEquals(0, said(Mood.SAD, 60).face(Face.TEARS).length());
    }

    @Test
    void theyComeSlowly() {
        assertTrue(said(Mood.CRYING, 1).face(Face.TEARS).y < said(Mood.CRYING, 4).face(Face.TEARS).y);
    }

    @Test
    void onlyTheSkinGoesBelowZero() {
        assertEquals(-1, Face.SKIN.least(0));
        assertEquals(0, Face.SKIN.least(1));
        assertEquals(0, Face.TEARS.least(0));
        assertEquals(-1, Face.LIDS.least(0));
        assertTrue(said(Mood.HORRIFIED, 60).face(Face.SKIN).x < -0.5);
        assertTrue(said(Mood.EMBARRASSED, 60).face(Face.SKIN).x > 0.9);
    }
}
