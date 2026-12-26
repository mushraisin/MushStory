package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.Locale;

/** How often something may happen for one player (D176). */
public enum Often {
    ONCE,
    /** Again when a new day of the game has begun. */
    DAY,
    ALWAYS;

    public final String id = name().toLowerCase(Locale.ROOT);

    public static final Codec<Often> CODEC = Primitives.enumOf(values(), o -> o.id);
}
