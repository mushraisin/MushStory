package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Parts of the body are hurt and have to be treated (D96, D98).
 *
 * @param hurt what is hurt at once
 * @param power 1 to 3, how badly
 * @param kind what kind of wound that is
 * @param heal what is well again at once
 * @param hits blows and arrows leave cuts
 * @param falls falling breaks the legs
 * @param burns fire and lava leave burns
 * @param harms what leaves which wound, goes before the rules of the mod (D99)
 * @param chance how easily blows, falls and fire leave wounds, 1 is usual
 * @param mend seconds until a wound is one step lighter by itself, 0: never
 * @param cures medicines of the author; one for the same item goes before that of the mod
 * @param kit the medicines of the mod help too
 * @param meter a small figure beside the hotbar
 * @param healed runs when the last wound is treated
 */
public record Wounds(
        boolean on,
        Optional<Part> hurt,
        int power,
        Kind kind,
        Optional<Part> heal,
        boolean hits,
        boolean falls,
        boolean burns,
        List<Harm> harms,
        double chance,
        double mend,
        List<Cure> cures,
        boolean kit,
        boolean meter,
        List<Action> healed)
        implements Own {
    /** The worst a wound can be. */
    public static final int WORST = 3;

    public String type() {
        return "wounds";
    }

    /** A story that has turned them off does not get those of the game back. */
    @Override
    public boolean stays() {
        return !on;
    }

    /** It only changes what is there. */
    public boolean once() {
        return hurt.isPresent() || heal.isPresent();
    }

    /** All that helps, the first one for an item counts. */
    public List<Cure> with() {
        if (!kit) return cures;
        List<Cure> all = new ArrayList<>(cures);
        for (Cure c : Medicines.KIT) if (cures.stream().noneMatch(x -> x.item().equals(c.item()))) all.add(c);
        return all;
    }

    public Optional<Cure> with(ResourceLocation item) {
        return with().stream().filter(c -> c.item().equals(item)).findFirst();
    }

    @Override
    public void look(Seen s) {
        s.actions("healed", healed);
        for (int i = 0; i < cures.size(); i++)
            s.actions("cures[" + i + "].then", cures.get(i).then());
    }

    /**
     * A medicine: any item, and what it does.
     *
     * @param part only for this one
     * @param kind only for wounds of this kind
     * @param way what the hand does with it
     * @param seconds how long it takes
     * @param power how many steps lighter the wound is then
     * @param lasts seconds until the wound is open again, 0: it stays closed
     * @param clean the wound is washed: the next medicine helps one step more and stays
     * @param numb wounds do not hinder for {@code time}
     * @param calm so much less fear
     * @param hearts so many hearts more, in halves
     * @param potion an effect of the game or of a mod for {@code time}
     * @param time seconds
     */
    public record Cure(
            ResourceLocation item,
            Optional<Part> part,
            Optional<Kind> kind,
            Way way,
            double seconds,
            int power,
            double lasts,
            boolean clean,
            boolean numb,
            int calm,
            int hearts,
            Optional<ResourceLocation> potion,
            double time,
            List<Action> then) {
        public boolean fits(Part p, Kind k) {
            return (part.isEmpty() || part.get().has(p)) && (kind.isEmpty() || kind.get() == k);
        }

        /** It is taken, not put on a wound. */
        public boolean taken() {
            return way == Way.DRINK;
        }

        /** What is seen on the body afterwards. */
        public Cloth cloth() {
            if (kind.isPresent() && kind.get() == Kind.BROKEN) return Cloth.SPLINT;
            return switch (way) {
                case WIND -> Cloth.BANDAGE;
                case TURN -> Cloth.BAND;
                case STITCH -> Cloth.STITCHES;
                case RUB -> clean ? Cloth.NONE : Cloth.SALVE;
                case HOLD -> Cloth.PATCH;
                case DRINK -> Cloth.NONE;
            };
        }
    }

    /**
     * What a certain harm leaves behind.
     *
     * @param by a creature, a character of the story or a kind of damage
     * @param part where; without it where the blow comes to
     * @param chance how often, 0 to 1; 0: this one never leaves a wound
     */
    public record Harm(ResourceLocation by, Kind kind, Optional<Part> part, int power, double chance) {}

    /** How easily one is hurt in the game itself, without an action of a story (D99). */
    public enum Level {
        OFF("off", 0, 0),
        LIGHT("light", 0.5, 180),
        USUAL("usual", 1, 600),
        HARD("hard", 1.8, 0);

        public final String id;
        private final Wounds rules;

        Level(String id, double chance, double mend) {
            this.id = id;
            rules = new Wounds(
                    true,
                    Optional.empty(),
                    2,
                    Kind.CUT,
                    Optional.empty(),
                    true,
                    true,
                    true,
                    List.of(),
                    chance,
                    mend,
                    List.of(),
                    true,
                    true,
                    List.of());
        }

        public Wounds rules() {
            return rules;
        }

        public static final Codec<Level> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Cloth {
        NONE,
        BANDAGE,
        SPLINT,
        BAND,
        STITCHES,
        SALVE,
        PATCH
    }

    public enum Kind {
        CUT("cut"),
        BROKEN("broken"),
        BURN("burn");

        public final String id;

        Kind(String id) {
            this.id = id;
        }

        public static final Codec<Kind> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What the hand does with a medicine. */
    public enum Way {
        /** Presses it on. */
        HOLD("hold"),
        /** Goes round and round. */
        WIND("wind"),
        /** Tightens it with two turns. */
        TURN("turn"),
        /** Goes to and fro. */
        RUB("rub"),
        /** From one point to the next. */
        STITCH("stitch"),
        /** Brings it to the mouth. */
        DRINK("drink");

        public final String id;

        Way(String id) {
            this.id = id;
        }

        public static final Codec<Way> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** Right and left are those of the player. */
    public enum Part {
        ALL("all"),
        HEAD("head"),
        BODY("body"),
        ARM_RIGHT("arm_right"),
        ARM_LEFT("arm_left"),
        LEG_RIGHT("leg_right"),
        LEG_LEFT("leg_left"),
        LIMBS("limbs");

        /** Those that can be hurt, without {@link #ALL} and {@link #LIMBS}. */
        public static final List<Part> EACH = List.of(HEAD, BODY, ARM_RIGHT, ARM_LEFT, LEG_RIGHT, LEG_LEFT);

        public final String id;

        Part(String id) {
            this.id = id;
        }

        public boolean has(Part p) {
            return this == ALL || this == p || this == LIMBS && p != HEAD && p != BODY;
        }

        public static final Codec<Part> CODEC = Primitives.enumOf(values(), o -> o.id);
    }
}
