package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.Locale;

/** What a player and a character do with each other while the game goes on (D30). */
public enum Together {
    /** Walks at the side, hand in hand. */
    HAND(0, -0.08),
    /** A hurt one leans on the player's shoulder. */
    SUPPORT(0, -0.45),
    /** Carried on both arms. */
    CARRY(0, -0.35),
    /** Carried on the back. */
    BACK(0, -0.2),
    HUG(60, -1),
    SHAKE(36, -1),
    /** The character hands something over. */
    GIVE(36, -1),
    /** The player hands something over. */
    TAKE(36, -1),
    /** Ends whatever lasts. */
    APART(0, 0);

    public final String id = name().toLowerCase(Locale.ROOT);
    /** How long a short moment takes; 0 for those that last until they are ended. */
    public final int ticks;
    /** What is taken from the speed of the player. */
    public final double slow;

    Together(int ticks, double slow) {
        this.ticks = ticks;
        this.slow = slow;
    }

    public boolean lasts() {
        return ticks == 0 && this != APART;
    }

    public static final Codec<Together> CODEC = Primitives.enumOf(values(), o -> o.id);
}
