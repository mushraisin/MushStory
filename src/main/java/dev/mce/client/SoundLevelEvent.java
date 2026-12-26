package dev.mce.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.neoforged.bus.api.Event;

/**
 * Asks how loud a sound may be now and how fast it goes; the story makes music quieter under a voice (D63) and
 * everything slow while the player concentrates (D89).
 */
public final class SoundLevelEvent extends Event {
    private final SoundInstance sound;
    private float level = 1, speed = 1, slider = -1;

    public SoundLevelEvent(SoundInstance sound) {
        this.sound = sound;
    }

    public SoundInstance sound() {
        return sound;
    }

    public float level() {
        return level;
    }

    public float speed() {
        return speed;
    }

    /** Another slider than that of its kind says how loud it is, 0..1. */
    public void slider(float at) {
        slider = at;
    }

    /** Less than 0 when it hangs on the slider of its kind like all sounds. */
    public float slider() {
        return slider;
    }

    public void slower(float to) {
        speed = Math.min(speed, to);
    }

    public void quieter(float to) {
        level = Math.min(level, to);
    }
}
