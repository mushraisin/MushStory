package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;

/**
 * How what belongs to the game itself goes in a story; each is a field of {@code project.json} of its own.
 *
 * @param wounds how easily the player is hurt (D99)
 * @param hunger how the player gets hungry and recovers (D100)
 * @param bag how much the player can carry (D102)
 * @param focus how long the player can concentrate (D126)
 * @param map what the map of the player looks like (D126)
 * @param moves how the body of the player goes, stands and climbs (D144)
 * @param face what moves in the face of the player (D156)
 * @param growth whether what the player does makes them better, and for how long (D130)
 * @param fragments whether money lies about in the world (D168)
 * @param sky the sky, the clouds and the light of the world (D198)
 * @param fine the same parts in every detail, each as its action; they go before the words (D199)
 * @param swaps what is used in place of things of mods that are not there (D202)
 * @param belt what is at the bottom of the screen (D101)
 * @param trade how villagers trade (D205)
 * @param stall the place where they do, or one that suits them
 * @param worlds what holds in all worlds that say nothing else (D254)
 */
public record Rules(
        Optional<Wounds.Level> wounds,
        Optional<Hunger.Level> hunger,
        Optional<Bag.Level> bag,
        Optional<Focus> focus,
        Optional<Map> map,
        Optional<Growth> growth,
        Optional<Manner> moves,
        Optional<Mien> face,
        Optional<Money.Level> fragments,
        Optional<Show.Weather> sky,
        Optional<Show.Kind> belt,
        List<Action> fine,
        List<Swap> swaps,
        Optional<Trade> trade,
        Optional<Places.ShopLook> stall,
        WorldRules worlds) {

    /** How villagers trade. */
    public enum Trade {
        /** In the window of the mod, fragments in place of emeralds. */
        FRAGMENTS("fragments"),
        EMERALDS("emeralds"),
        /** As in the game. */
        OFF("off");

        public final String id;

        Trade(String id) {
            this.id = id;
        }

        static final Codec<Trade> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What is used while a thing of a mod is not there (D202). */
    public record Swap(String missing, String use) {
        static final Codec<Swap> CODEC = StrictCodec.of(RecordCodecBuilder.<Swap>mapCodec(i -> i.group(
                        dev.mce.data.codec.Fields.req("missing", Codec.STRING).forGetter(Swap::missing),
                        dev.mce.data.codec.Fields.req("use", Codec.STRING).forGetter(Swap::use))
                .apply(i, Swap::new)));
    }

    /** What can be in {@code fine}: only what is always there. */
    private static com.mojang.serialization.DataResult<List<Action>> kept(List<Action> all) {
        for (Action a : all)
            if (!a.type().matches("wounds|hunger|bag|focus|map|growth|purse|belt|outdoors"))
                return com.mojang.serialization.DataResult.error(() -> "'" + a.type() + "' is no rule of a story");
        return com.mojang.serialization.DataResult.success(all);
    }

    /** Concentration. */
    public enum Focus {
        OFF("off", 0, 0),
        SHORT("short", 5, 24),
        USUAL("usual", 8, 16),
        LONG("long", 14, 12);

        public final String id;
        private final Sleuth.Focus rules;

        Focus(String id, double seconds, double refill) {
            this.id = id;
            rules = new Sleuth.Focus(seconds > 0, seconds, refill, true, true, Enums.Look.SEPIA);
        }

        public Sleuth.Focus rules() {
            return rules;
        }

        static final Codec<Focus> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** The map of the land around the player, as far as they have seen it. */
    public enum Map {
        OFF("off", null),
        MIST("mist", Atlas.Look.MIST),
        TABLE("table", Atlas.Look.TABLE),
        PAPER("paper", Atlas.Look.PAPER),
        NIGHT("night", Atlas.Look.NIGHT);

        /** So wide is it. */
        private static final int SIZE = 512;

        public final String id;
        private final Atlas.Chart rules;

        Map(String id, Atlas.Look look) {
            this.id = id;
            rules = new Atlas.Chart(
                    look != null,
                    "map",
                    look == null ? Atlas.Look.MIST : look,
                    List.of(),
                    Atlas.From.NEVER,
                    SIZE,
                    false,
                    false,
                    false);
        }

        public Atlas.Chart rules() {
            return rules;
        }

        static final Codec<Map> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** Skills out of memories. */
    public enum Growth {
        OFF("off", false, false, 0),
        /** Only what the story gives, and that stays. */
        STORY("story", true, false, 0),
        LONG("long", true, true, 2 * Grow.Skills.FADES),
        USUAL("usual", true, true, Grow.Skills.FADES),
        SHORT("short", true, true, Grow.Skills.FADES / 2);

        public final String id;
        private final Grow.Skills rules;

        Growth(String id, boolean on, boolean earn, int fades) {
            this.id = id;
            rules = new Grow.Skills(on, "wing", "facing", Grow.Where.PLACE, false, earn, fades, false, List.of(), List.of(), List.of());
        }

        public Grow.Skills rules() {
            return rules;
        }

        static final Codec<Growth> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    static final MapCodec<Rules> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("wounds", Wounds.Level.CODEC).forGetter(Rules::wounds),
                    opt("hunger", Hunger.Level.CODEC).forGetter(Rules::hunger),
                    opt("bag", Bag.Level.CODEC).forGetter(Rules::bag),
                    opt("focus", Focus.CODEC).forGetter(Rules::focus),
                    opt("map", Map.CODEC).forGetter(Rules::map),
                    opt("growth", Growth.CODEC).forGetter(Rules::growth),
                    opt("moves", Manner.CODEC).forGetter(Rules::moves),
                    opt("face", Mien.CODEC).forGetter(Rules::face),
                    opt("fragments", Money.Level.CODEC).forGetter(Rules::fragments),
                    opt("sky", Show.Weather.CODEC).forGetter(Rules::sky),
                    opt("belt", Show.Kind.CODEC).forGetter(Rules::belt),
                    opt("fine", Codec.lazyInitialized(() -> Reel.NESTED.validate(Rules::kept)), List.<Action>of()).forGetter(Rules::fine),
                    opt("swaps", IndexedListCodec.of(Swap.CODEC), List.<Swap>of()).forGetter(Rules::swaps),
                    opt("trade", Trade.CODEC).forGetter(Rules::trade),
                    opt("stall", Places.ShopLook.CODEC).forGetter(Rules::stall),
                    WorldRules.MAP.forGetter(Rules::worlds))
            .apply(i, Rules::new));
}
