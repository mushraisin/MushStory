package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;

/** The places a mechanic may happen at. */
public final class Places {
    private Places() {}

    /** Where clues are put together (D165). */
    public enum BoardLook {
        RAIN("rain"),
        CABIN("cabin"),
        CANDLES("candles");

        public final String id;

        BoardLook(String id) {
            this.id = id;
        }

        public static final Codec<BoardLook> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** Where things are sold (D166). */
    public enum ShopLook {
        WAGON("wagon"),
        HOLD("hold"),
        JARS("jars");

        public final String id;

        ShopLook(String id) {
            this.id = id;
        }

        public static final Codec<ShopLook> CODEC = Primitives.enumOf(values(), o -> o.id);
    }
}
