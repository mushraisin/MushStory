package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;

/** Whether a character is a man or a woman (D217): their lines without a voice sound lower or higher. */
public enum Gender {
    MALE("male"),
    FEMALE("female");

    public final String id;

    Gender(String id) {
        this.id = id;
    }

    public static final Codec<Gender> CODEC = Primitives.enumOf(values(), o -> o.id);
}
