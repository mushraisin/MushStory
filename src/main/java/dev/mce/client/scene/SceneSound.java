package dev.mce.client.scene;

import dev.mce.client.sound.StoryTone;
import dev.mce.runtime.timeline.Loudness;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * A scene sound with fade-in and a fade-out that comes before its end or when the scene ends. It can begin
 * in its middle, so music fits the picture wherever a scene is looked at (D186).
 */
final class SceneSound extends AbstractTickableSoundInstance implements StoryTone {
    private final Loudness loud;
    /** How loud music may be while this one is heard. */
    final float duck;

    /** Seconds of the file that are left out. */
    private final double skip;
    /** When it is over, in ticks since it should have begun, or -1. */
    private final int until;

    private int age;
    private int fading = -1;
    private final boolean tone;
    boolean still;

    SceneSound(
            SoundEvent event,
            SoundSource source,
            boolean tone,
            Loudness loud,
            float pitch,
            float duck,
            boolean positional,
            double x,
            double y,
            double z,
            double skip,
            int late,
            int until) {
        super(event, source, RandomSource.create());
        this.loud = loud;
        this.tone = tone;
        this.pitch = pitch;
        this.duck = duck;
        this.age = late;
        this.volume = Math.max(0.001f, (float) loud.at(late, until));
        this.attenuation = positional ? SoundInstance.Attenuation.LINEAR : SoundInstance.Attenuation.NONE;
        this.relative = !positional;
        this.x = x;
        this.y = y;
        this.z = z;
        this.skip = skip;
        this.until = until;
    }

    @Override
    public boolean tone() {
        return tone;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager all) {
        WeighedSoundEvents found = super.resolve(all);
        // only what is read piece by piece can begin in the middle
        if (skip > 0 && sound != null && sound != SoundManager.EMPTY_SOUND && !sound.shouldStream())
            sound = new Sound(
                    sound.getLocation(),
                    sound.getVolume(),
                    sound.getPitch(),
                    sound.getWeight(),
                    sound.getType(),
                    true,
                    false,
                    sound.getAttenuationDistance());
        return found;
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary files, Sound sound, boolean looping) {
        var stream = super.getStream(files, sound, looping);
        return skip <= 0 ? stream : stream.thenApplyAsync(s -> without(s, skip), Util.nonCriticalIoPool());
    }

    private static AudioStream without(AudioStream s, double seconds) {
        var f = s.getFormat();
        long left = (long) (seconds * f.getSampleRate()) * f.getFrameSize();
        try {
            while (left > 0) {
                int got = s.read((int) Math.min(left, 1 << 16)).remaining();
                if (got == 0) break; // it is shorter than that
                left -= got;
            }
        } catch (IOException e) {
            throw new CompletionException(e);
        }
        return s;
    }

    /** Scene over: fade out (or stop now when there is no fade-out). */
    void release() {
        if (loud.out() <= 0) stop();
        else if (fading < 0) fading = 0;
    }

    @Override
    public void tick() {
        if (still) return;
        age++;
        double v = loud.at(age, until);
        if (fading >= 0) {
            v *= Loudness.soft(1 - ++fading / (double) loud.out());
            if (fading >= loud.out()) stop();
        }
        if (until >= 0 && age >= until) stop();
        volume = Math.max(0.001f, (float) v);
    }
}
