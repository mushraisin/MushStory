package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;

/** A spot on a body another character can put a hand on (D25). */
public enum Contact {
    RIGHT_HAND("right_hand"),
    LEFT_HAND("left_hand"),
    RIGHT_SHOULDER("right_shoulder"),
    LEFT_SHOULDER("left_shoulder"),
    RIGHT_CHEEK("right_cheek"),
    LEFT_CHEEK("left_cheek"),
    HEAD("head"),
    CHEST("chest"),
    BACK("back"),
    WAIST("waist");

    /** Which hand reaches. */
    public enum Hand {
        RIGHT("right"),
        LEFT("left"),
        BOTH("both");

        public final String id;

        Hand(String id) {
            this.id = id;
        }

        public boolean uses(boolean right) {
            return this == BOTH || this == RIGHT == right;
        }

        public static final Codec<Hand> CODEC = Primitives.enumOf(values(), h -> h.id);
    }

    public final String id;

    Contact(String id) {
        this.id = id;
    }

    public boolean hand() {
        return this == RIGHT_HAND || this == LEFT_HAND;
    }

    /** The same spot on the other side. */
    public Contact other() {
        return switch (this) {
            case RIGHT_HAND -> LEFT_HAND;
            case LEFT_HAND -> RIGHT_HAND;
            case RIGHT_SHOULDER -> LEFT_SHOULDER;
            case LEFT_SHOULDER -> RIGHT_SHOULDER;
            case RIGHT_CHEEK -> LEFT_CHEEK;
            case LEFT_CHEEK -> RIGHT_CHEEK;
            default -> this;
        };
    }

    public static final Codec<Contact> CODEC = Primitives.enumOf(values(), c -> c.id);
}
