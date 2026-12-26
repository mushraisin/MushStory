package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.List;

/**
 * Food and how the body recovers (D100). Food never gives health; health comes back with time, once wounds are treated.
 *
 * @param add changes how full the player is at once, -100 to 100; the rules that are on stay
 * @param days days of the game from full to empty for somebody who does not hurry; 0: they do not get hungry
 * @param heal seconds for half a heart, 0: health does not come back by itself
 * @param varied the same food again and again fills less
 * @param warm a hot meal helps to recover
 * @param gives a meal gives something for a while: meat strength, vegetables help wounds (D133)
 * @param harm an empty stomach takes health, never the last hearts
 * @param hungry runs when the player begins to feel it
 * @param empty runs when the stomach has become empty
 */
public record Hunger(
        boolean on,
        double add,
        double days,
        double heal,
        boolean varied,
        boolean warm,
        boolean gives,
        boolean harm,
        List<Action> hungry,
        List<Action> empty)
        implements Own {
    public String type() {
        return "hunger";
    }

    /** Hunger as the game has it does not come back by itself once a story has turned this off. */
    @Override
    public boolean stays() {
        return !on;
    }

    @Override
    public void look(Seen s) {
        s.actions("hungry", hungry);
        s.actions("empty", empty);
    }

    /** How it is in the game itself, without an action of a story. */
    public enum Level {
        GAME("game", 0, 0, false),
        NEVER("never", 0, 15, false),
        SLOW("slow", 6, 12, false),
        USUAL("usual", 3, 20, true),
        HARD("hard", 1.5, 40, true);

        public final String id;
        private final Hunger rules;

        Level(String id, double days, double heal, boolean harm) {
            this.id = id;
            rules = new Hunger(!id.equals("game"), 0, days, heal, true, true, true, harm, List.of(), List.of());
        }

        public Hunger rules() {
            return rules;
        }

        public static final Codec<Level> CODEC = Primitives.enumOf(values(), o -> o.id);
    }
}
