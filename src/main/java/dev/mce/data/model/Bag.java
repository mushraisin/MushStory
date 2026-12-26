package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.resources.ResourceLocation;

/**
 * What the player carries lies in cells: each thing takes as many as it is large (D102).
 *
 * @param width of the pockets everybody has, in cells
 * @param sizes other sizes than the usual ones
 * @param packs other things that are worn as a backpack
 * @param slots at hand, beside the two large ones and the other hand (D154)
 * @param belts other things that are worn as a belt
 * @param lamp when a light on the belt burns (D175)
 */
public record Bag(
        boolean on,
        int width,
        int height,
        List<Sized> sizes,
        List<Pack> packs,
        int slots,
        List<Belt> belts,
        Lamp lamp)
        implements Own {
    /** The game has 27 slots for what lies there. */
    public static final int MOST = 27;
    /** So many slots there can be at hand beside the large ones, and so many there are usually. */
    public static final int HAND = 7, FEW = 3;

    public Bag(boolean on, int width, int height) {
        this(on, width, height, List.of(), List.of(), FEW, List.of(), Lamp.DARK);
    }

    public String type() {
        return "bag";
    }

    @Override
    public boolean stays() {
        return !on;
    }

    @Override
    public void look(Seen s) {
        if (width * height > MOST) s.error("width", "too_many", "pockets may have " + MOST + " cells at most");
    }

    /** @param item an item, or {@code #} and a tag */
    public record Sized(String item, int width, int height) {
        static final Codec<Sized> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING.fieldOf("item").forGetter(Sized::item),
                        opt("width", Codec.intRange(1, 4), 1).forGetter(Sized::width),
                        opt("height", Codec.intRange(1, 4), 1).forGetter(Sized::height))
                .apply(i, Sized::new));
    }

    public record Pack(ResourceLocation item, int width, int height, Look look) {
        static final Codec<Pack> CODEC = RecordCodecBuilder.create(i -> i.group(
                        ResourceLocation.CODEC.fieldOf("item").forGetter(Pack::item),
                        opt("width", Codec.intRange(1, 9), 6).forGetter(Pack::width),
                        opt("height", Codec.intRange(1, 7), 4).forGetter(Pack::height),
                        opt("look", Look.CODEC, Look.LEATHER).forGetter(Pack::look))
                .apply(i, Pack::new));
    }

    /**
     * The slots a belt adds at hand.
     *
     * @param slots usual ones
     * @param hidden what is there is not lost with the life
     */
    public record Belt(ResourceLocation item, int weapons, int lights, int hidden, int slots) {
        private static final Codec<Integer> MANY = Codec.intRange(0, 4);
        static final Codec<Belt> CODEC = RecordCodecBuilder.create(i -> i.group(
                        ResourceLocation.CODEC.fieldOf("item").forGetter(Belt::item),
                        opt("weapons", MANY, 0).forGetter(Belt::weapons),
                        opt("lights", MANY, 0).forGetter(Belt::lights),
                        opt("hidden", MANY, 0).forGetter(Belt::hidden),
                        opt("slots", MANY, 1).forGetter(Belt::slots))
                .apply(i, Belt::new));

        /** From left to right, no more than there is room for. */
        public List<Loop> loops() {
            List<Loop> out = new ArrayList<>(Collections.nCopies(weapons, Loop.QUICK));
            out.addAll(Collections.nCopies(lights, Loop.LIGHT));
            out.addAll(Collections.nCopies(hidden, Loop.HIDDEN));
            out.addAll(Collections.nCopies(slots, Loop.PLAIN));
            return out.subList(0, Math.min(HAND, out.size()));
        }
    }

    /** What a slot of a belt is for. */
    public enum Loop {
        PLAIN,
        /** What hangs there gives light with both hands free. */
        LIGHT,
        /** A weapon from there strikes with full force at once. */
        QUICK,
        /** What is there is not lost with the life. */
        HIDDEN;

        public final String id = name().toLowerCase(Locale.ROOT);
    }

    public enum Lamp {
        /** At night and where there is no light; it saves what it burns. */
        DARK,
        ALWAYS;

        public final String id = name().toLowerCase(Locale.ROOT);
        public static final Codec<Lamp> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Look {
        CLOTH,
        LEATHER,
        HUNTER,
        TRAVELLER;

        public final String id = name().toLowerCase(Locale.ROOT);
        public static final Codec<Look> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** How it is in the game itself. */
    public enum Level {
        GAME("game", false, 1, 1),
        SMALL("small", true, 4, 2),
        USUAL("usual", true, 5, 3),
        BIG("big", true, 9, 3);

        public final String id;
        private final Bag rules;

        Level(String id, boolean on, int width, int height) {
            this.id = id;
            rules = new Bag(on, width, height);
        }

        public Bag rules() {
            return rules;
        }

        public static final Codec<Level> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public static final MapCodec<Bag> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("on", Codec.BOOL, true).forGetter(Bag::on),
                    opt("width", Codec.intRange(1, 9), 5).forGetter(Bag::width),
                    opt("height", Codec.intRange(1, 5), 3).forGetter(Bag::height),
                    opt("sizes", Sized.CODEC.listOf(), List.<Sized>of()).forGetter(Bag::sizes),
                    opt("packs", Pack.CODEC.listOf(), List.<Pack>of()).forGetter(Bag::packs),
                    opt("slots", Codec.intRange(0, HAND), FEW).forGetter(Bag::slots),
                    opt("belts", Belt.CODEC.listOf(), List.<Belt>of()).forGetter(Bag::belts),
                    opt("lamp", Lamp.CODEC, Lamp.DARK).forGetter(Bag::lamp))
            .apply(i, Bag::new));

    public static final Codec<Bag> CODEC = MAP.codec();
}
