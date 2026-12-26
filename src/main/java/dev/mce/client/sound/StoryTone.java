package dev.mce.client.sound;

import net.minecraft.client.resources.sounds.SoundInstance;

/**
 * Music of a story (D188). It has a slider of its own: whoever has switched off the music of the game still hears it.
 * The game drops every sound whose own kind is turned down to nothing, so this one is of no kind for it.
 */
public interface StoryTone {
    /** Not every sound of a scene is music. */
    boolean tone();

    static boolean is(SoundInstance s) {
        return s instanceof StoryTone t && t.tone();
    }
}
