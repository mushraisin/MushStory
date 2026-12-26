package dev.mce.client.sound;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.neoforged.bus.api.Event;

/** The game asks for a sound it has no file of; the story may have it (D64). */
public abstract class StorySoundEvent extends Event {
    private final String id;

    private StorySoundEvent(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** Is there such a sound? */
    public static final class Find extends StorySoundEvent {
        public WeighedSoundEvents found;

        public Find(String id) {
            super(id);
        }
    }

    /** What is in it. */
    public static final class Open extends StorySoundEvent {
        public final boolean looping;
        public CompletableFuture<AudioStream> stream;

        public Open(String id, boolean looping) {
            super(id);
            this.looping = looping;
        }
    }
}
