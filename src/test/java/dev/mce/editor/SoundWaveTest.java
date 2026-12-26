package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SoundWaveTest {
    private static final float RATE = 11025;

    /** A low knock on every beat, a quiet high one between two of them, and a long tone behind. */
    private static float[] song(double bpm, double seconds, double first) {
        float[] out = new float[(int) (seconds * RATE)];
        Random r = new Random(4);
        for (int i = 0; i < out.length; i++) {
            double t = i / RATE, beat = (t - first) * bpm / 60, in = (beat - Math.floor(beat)) * 60 / bpm;
            double half = (beat + 0.5 - Math.floor(beat + 0.5)) * 60 / bpm;
            if (t >= first) out[i] += (float) (0.7 * Math.exp(-in * 18) * Math.sin(2 * Math.PI * 70 * in));
            if (t >= first) out[i] += (float) (0.12 * Math.exp(-half * 60) * (r.nextDouble() * 2 - 1));
            out[i] += (float) (0.1 * Math.sin(2 * Math.PI * 220 * t));
        }
        return out;
    }

    @ParameterizedTest
    @ValueSource(doubles = {72, 90, 104, 128, 140})
    void theBeatOfASongIsFound(double bpm) {
        SoundWave w = SoundWave.of(song(bpm, 24, 0.3), RATE);
        assertEquals(480, w.ticks(), 0.1);
        assertEquals(bpm, w.bpm(), bpm * 0.015);
        // all of them, none between, and each on its knock
        assertEquals(24 * bpm / 60, w.beats().size(), 2.5);
        for (double t : w.beats()) {
            double beat = (t / 20 - 0.3) * bpm / 60;
            assertEquals(Math.rint(beat), beat, 0.09, "a beat at " + t);
        }
    }

    @Test
    void aSoundWithoutABeatHasNone() {
        float[] wind = new float[(int) (20 * RATE)];
        for (int i = 0; i < wind.length; i++) wind[i] = (float) (0.3 * Math.sin(2 * Math.PI * 110 * i / RATE));
        assertEquals(0, SoundWave.of(wind, RATE).bpm());
        assertEquals(SoundWave.NONE, SoundWave.of(new float[0], RATE));
    }

    @Test
    void aShortKnockHasOnlyItsWave() {
        SoundWave w = SoundWave.of(song(120, 1, 0), RATE);
        assertTrue(w.beats().isEmpty());
        assertEquals(40, w.loud().length);
        assertTrue(w.loud()[0] > w.loud()[8]);
    }
}
