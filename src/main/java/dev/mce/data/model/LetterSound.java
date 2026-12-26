package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;

/** What is heard while the letters of a line come that nobody speaks (D216). */
public enum LetterSound {
    SOFT("soft"),
    NONE("none");

    /** What a line with this sound is called on its way to the player when a woman says it (D217). */
    public static final String HIGH = "high";

    public final String id;

    LetterSound(String id) {
        this.id = id;
    }

    public static final Codec<LetterSound> CODEC = Primitives.enumOf(values(), o -> o.id);

    /** For a line of somebody with a low or a high voice. */
    public String of(boolean high) {
        return this == SOFT && high ? HIGH : id;
    }

    /** What a document says; an unknown one is silent. */
    public static LetterSound named(String id) {
        for (LetterSound s : values()) if (s.id.equals(id)) return s;
        return NONE;
    }
}
