package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;

/** The form of a body that wears the skin of a player (D217): the usual box, or a woman with a waist and a bust. */
public enum Figure {
    USUAL("none", 0),
    SMALL("small", 0.8f),
    MEDIUM("medium", 1.45f),
    LARGE("large", 2.1f);

    public final String id;
    /** How far the bust stands out, in pixels of a skin. */
    public final float bust;

    Figure(String id, float bust) {
        this.id = id;
        this.bust = bust;
    }

    public static final Codec<Figure> CODEC = Primitives.enumOf(values(), o -> o.id);

    public static Figure named(String id) {
        for (Figure f : values()) if (f.id.equals(id)) return f;
        return USUAL;
    }
}
