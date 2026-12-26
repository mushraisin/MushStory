package dev.mce.client.dialogue;

import dev.mce.client.MceSounds;
import dev.mce.client.config.ClientConfig;
import dev.mce.data.model.LetterSound;
import dev.mce.runtime.anim.LetterBeat;
import dev.mce.runtime.net.DialoguePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;

/** Lines without a voice are heard as their letters come (D216). */
public final class LetterSounds {
    /** So much a woman sounds over a man. */
    private static final float HIGHER = 1.5f;

    private final ClientConfig config;
    private LetterBeat beat;
    private boolean heard, high;

    LetterSounds(ClientConfig config) {
        this.config = config;
    }

    void begin(DialoguePayloads.Line line, String text) {
        high = line.letters().equals(LetterSound.HIGH);
        heard = line.voice().isEmpty() && (high || line.letters().equals(LetterSound.SOFT.id));
        beat = new LetterBeat(text);
    }

    /** Once a tick while the letters come. */
    void tick(int letters) {
        if (beat == null || !heard) return;
        char c = beat.tick(letters);
        float loud = (float) config.letterSounds();
        if (c != 0 && loud > 0) Minecraft.getInstance().getSoundManager().play(one(c, high, beat.first() ? loud : loud * 0.7f));
    }

    private static SoundInstance one(char letter, boolean high, float loud) {
        float pitch = LetterBeat.pitch(letter) * (high ? HIGHER : 1);
        return SimpleSoundInstance.forUI(MceSounds.of("letter_soft"), pitch, loud * 0.6f);
    }

    /** A word of it, for the author who chooses. */
    public static void sample(boolean high) {
        String word = "mushstory";
        for (int i = 0; i < word.length(); i++)
            Minecraft.getInstance().getSoundManager().playDelayed(one(word.charAt(i), high, i == 0 ? 1 : 0.7f), 1 + i);
    }
}
