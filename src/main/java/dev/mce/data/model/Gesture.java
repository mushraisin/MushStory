package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.Locale;

/** An answer without words (D123). */
public enum Gesture {
    NOD,
    SHAKE,
    AWAY,
    SILENT;

    public final String id = name().toLowerCase(Locale.ROOT);

    public static final Codec<Gesture> CODEC = Primitives.enumOf(values(), g -> g.id);

    /** What it is called when the author has written nothing else. */
    public String words() {
        return "mce.gesture." + id;
    }

    /** How it is shown what can be done. */
    public enum Signs {
        HEADS,
        MIRROR,
        SPARK;

        public final String id = name().toLowerCase(Locale.ROOT);

        public static final Codec<Signs> CODEC = Primitives.enumOf(values(), s -> s.id);
    }
}
