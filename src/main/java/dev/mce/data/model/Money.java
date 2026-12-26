package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Fragments, the money of the mod (D168): a purse of its own, and pieces that lie about in the world. */
public sealed interface Money extends Own {
    ResourceLocation ITEM = ResourceLocation.fromNamespaceAndPath("mce", "fragment");

    /**
     * How the purse of the player goes.
     *
     * @param every minutes on the way between two finds, 0: nothing lies about by itself
     * @param least so many are in a find
     * @param loses of a hundred, what stays at the place of a death until the player comes for it
     */
    record Purse(boolean on, int every, int least, int most, int loses) implements Money {
        public String type() {
            return "purse";
        }

        @Override
        public boolean stays() {
            return true;
        }

        @Override
        public void look(Seen s) {
            if (most < least) s.error("most", "MONEY", "'most' is less than 'least'");
        }
    }

    /**
     * Pieces lie about; every player finds their own.
     *
     * @param id several of them go on side by side
     * @param anchor the middle; without one it is where the player stands
     * @param count so many fragments are in all pieces together
     * @param radius how far from the middle they lie, in blocks
     * @param then when the last one is taken
     */
    record Scatter(String id, Optional<String> anchor, int count, double radius, List<Action> then) implements Money {
        public String type() {
            return "scatter";
        }

        @Override
        public String name() {
            return id;
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    /** How it is in the game itself, without an action of a story. */
    enum Level {
        OFF("off", 0, 0, 0, 0),
        /** Only what the story gives and lays out. */
        STORY("story", 0, 0, 0, 0),
        RARE("rare", 25, 2, 5, 25),
        USUAL("usual", 12, 3, 7, 25),
        OFTEN("often", 5, 4, 9, 10);

        public final String id;
        private final Purse rules;

        Level(String id, int every, int least, int most, int loses) {
            this.id = id;
            rules = new Purse(!id.equals("off"), every, least, most, loses);
        }

        public Purse rules() {
            return rules;
        }

        public static final Codec<Level> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "purse",
                        RecordCodecBuilder.<Purse>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Purse::on),
                                        opt("every", Primitives.intRange(0, 1000), 12)
                                                .forGetter(Purse::every),
                                        opt("least", Primitives.intRange(1, 1000), 3)
                                                .forGetter(Purse::least),
                                        opt("most", Primitives.intRange(1, 1000), 7)
                                                .forGetter(Purse::most),
                                        opt("loses", Primitives.intRange(0, 100), 25)
                                                .forGetter(Purse::loses))
                                .apply(i, Purse::new)))
                .add(
                        "scatter",
                        RecordCodecBuilder.<Scatter>mapCodec(i -> i.group(
                                        opt("id", Primitives.LOCAL, "fragments").forGetter(Scatter::id),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Scatter::anchor),
                                        opt("count", Primitives.intRange(1, 6400), 5)
                                                .forGetter(Scatter::count),
                                        opt("radius", Primitives.doubleRange(0, 32), 2.5)
                                                .forGetter(Scatter::radius),
                                        opt("then", Reel.NESTED, List.<Action>of())
                                                .forGetter(Scatter::then))
                                .apply(i, Scatter::new)));
    }
}
