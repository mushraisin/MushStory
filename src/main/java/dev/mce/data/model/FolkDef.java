package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.React.On;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Characters who belong together (D281): a village, a guard, a crew. They have one opinion of a player, tell each other
 * what one of them has seen, and talk among themselves.
 *
 * @param item stands for them in windows
 * @param start what they think of a player before anything has happened, 0 to {@link #MOST}
 * @param late so many seconds later everybody knows, when the witness finds nobody to tell
 * @param caught happens when the player speaks to a witness who is on the way to tell
 * @param others what else changes with the opinion of these
 * @param lines each of them may say to a player who passes by
 * @param chats what two who stand together say to each other
 * @param common all players share one opinion
 * @param shown the players see what they think of them
 */
public record FolkDef(
        String name,
        Optional<String> about,
        Optional<Integer> color,
        Optional<ResourceLocation> item,
        List<ResourceLocation> members,
        double start,
        List<Step> steps,
        List<Deed> deeds,
        News news,
        int late,
        List<Action> caught,
        List<Other> others,
        List<Line> lines,
        List<Chat> chats,
        boolean common,
        boolean shown) {
    public static final int MOST = 100;

    /** How the others hear of it. */
    public enum News {
        AT_ONCE("at_once"),
        /** Who has seen it goes to another one and tells. */
        BY_WORD("by_word");

        public final String id;

        News(String id) {
            this.id = id;
        }

        public static final Codec<News> CODEC = Primitives.enumOf(values(), n -> n.id);
    }

    /**
     * What they think from here on, up to the next step.
     *
     * @param talks they speak with the player; else they only say {@code says}
     * @param prices of what they sell the player, in hundredths of the usual ones
     * @param then happens when their opinion comes to this step, from above or from below
     */
    public record Step(double from, String name, boolean talks, Optional<String> says, int prices, List<Action> then) {
        /** What is usual. */
        public static final int USUAL = 100;

        static final Codec<Step> CODEC = StrictCodec.of(RecordCodecBuilder.<Step>mapCodec(i -> i.group(
                        opt("from", much(), 0.0).forGetter(Step::from),
                        req("name", Primitives.TEXT_KEY).forGetter(Step::name),
                        opt("talks", Codec.BOOL, true).forGetter(Step::talks),
                        opt("says", Primitives.TEXT_KEY).forGetter(Step::says),
                        opt("prices", Codec.intRange(10, 1000), USUAL).forGetter(Step::prices),
                        opt("then", NESTED, List.<Action>of()).forGetter(Step::then))
                .apply(i, Step::new)));
    }

    /**
     * Something the player does before the eyes of one of them.
     *
     * @param to one of {@link #SEEN}
     * @param item the thing that is given; for other deeds what is in the hand
     * @param says what the witness tells the others
     */
    public record Deed(
            On to, Optional<IdOrTag> item, double much, Optional<String> says, Optional<Often> often, Optional<Expr> require) {
        static final Codec<Deed> CODEC = StrictCodec.of(RecordCodecBuilder.<Deed>mapCodec(i -> i.group(
                        req("to", On.CODEC).forGetter(Deed::to),
                        opt("item", IdOrTag.CODEC).forGetter(Deed::item),
                        opt("much", Primitives.doubleRange(-MOST, MOST), -10.0).forGetter(Deed::much),
                        opt("says", Primitives.TEXT_KEY).forGetter(Deed::says),
                        opt("often", Often.CODEC).forGetter(Deed::often),
                        opt("require", ExprCodec.CODEC).forGetter(Deed::require))
                .apply(i, Deed::new)));

        /** A present counts once a day. */
        public Often usual() {
            return often.orElse(to == On.GIFT ? Often.DAY : Often.ALWAYS);
        }
    }

    /** Only what happens in a moment can be told. */
    public static final List<On> SEEN = List.of(On.HIT, On.STEALS, On.BREAKS, On.KILLS, On.HELPS, On.GIFT);

    /** @param share of every change; below 0 these two are enemies */
    public record Other(ResourceLocation folk, double share) {
        static final Codec<Other> CODEC = StrictCodec.of(RecordCodecBuilder.<Other>mapCodec(i -> i.group(
                        req("folk", Primitives.ID).forGetter(Other::folk),
                        opt("share", Primitives.doubleRange(-1, 1), 0.5).forGetter(Other::share))
                .apply(i, Other::new)));
    }

    /** Said only while their opinion is between {@code from} and {@code to}. */
    public record Line(String text, double from, double to, Optional<Expr> require) {
        static final Codec<Line> CODEC = StrictCodec.of(RecordCodecBuilder.<Line>mapCodec(i -> i.group(
                        req("text", Primitives.TEXT_KEY).forGetter(Line::text),
                        opt("from", much(), 0.0).forGetter(Line::from),
                        opt("to", much(), (double) MOST).forGetter(Line::to),
                        opt("require", ExprCodec.CODEC).forGetter(Line::require))
                .apply(i, Line::new)));
    }

    /** @param says by turns, the first one begins */
    public record Chat(List<String> says, double from, double to, Optional<Expr> require) {
        static final Codec<Chat> CODEC = StrictCodec.of(RecordCodecBuilder.<Chat>mapCodec(i -> i.group(
                        opt("says", IndexedListCodec.of(Primitives.TEXT_KEY, 0, 12), List.<String>of())
                                .forGetter(Chat::says),
                        opt("from", much(), 0.0).forGetter(Chat::from),
                        opt("to", much(), (double) MOST).forGetter(Chat::to),
                        opt("require", ExprCodec.CODEC).forGetter(Chat::require))
                .apply(i, Chat::new)));
    }

    private static Codec<Double> much() {
        return Primitives.doubleRange(0, MOST);
    }

    /** Names for those who have none of their own. */
    private static final List<Step> USUAL = List.of(usual(0, 0), usual(20, 1), usual(40, 2), usual(65, 3), usual(85, 4));

    private static Step usual(double from, int i) {
        return new Step(from, "mce.play.standing." + i, true, Optional.empty(), Step.USUAL, List.of());
    }

    public static final Codec<FolkDef> CODEC = StrictCodec.of(RecordCodecBuilder.<FolkDef>mapCodec(i -> i.group(
                    req("name", Primitives.TEXT_KEY).forGetter(FolkDef::name),
                    opt("about", Primitives.TEXT_KEY).forGetter(FolkDef::about),
                    opt("color", Primitives.COLOR_RGB).forGetter(FolkDef::color),
                    opt("item", Primitives.ID).forGetter(FolkDef::item),
                    opt("members", IndexedListCodec.of(Primitives.ID, 0, 64), List.<ResourceLocation>of())
                            .forGetter(FolkDef::members),
                    opt("start", much(), 50.0).forGetter(FolkDef::start),
                    opt("steps", IndexedListCodec.of(Step.CODEC, 0, 12), List.<Step>of())
                            .forGetter(FolkDef::steps),
                    opt("deeds", IndexedListCodec.of(Deed.CODEC, 0, 32), List.<Deed>of())
                            .forGetter(FolkDef::deeds),
                    opt("news", News.CODEC, News.AT_ONCE).forGetter(FolkDef::news),
                    opt("late", Primitives.intRange(1, 3600), 60).forGetter(FolkDef::late),
                    opt("caught", NESTED, List.<Action>of()).forGetter(FolkDef::caught),
                    opt("others", IndexedListCodec.of(Other.CODEC, 0, 16), List.<Other>of())
                            .forGetter(FolkDef::others),
                    opt("lines", IndexedListCodec.of(Line.CODEC, 0, 64), List.<Line>of())
                            .forGetter(FolkDef::lines),
                    opt("chats", IndexedListCodec.of(Chat.CODEC, 0, 32), List.<Chat>of())
                            .forGetter(FolkDef::chats),
                    opt("common", Codec.BOOL, false).forGetter(FolkDef::common),
                    opt("shown", Codec.BOOL, true).forGetter(FolkDef::shown))
            .apply(i, FolkDef::new)));

    public List<Step> names() {
        return steps.isEmpty() ? USUAL : steps;
    }

    /** What they think when it is so much. */
    public Step step(double much) {
        Step best = null;
        for (Step s : names()) if (best == null || s.from <= much && (s.from >= best.from || best.from > much)) best = s;
        return best;
    }
}
