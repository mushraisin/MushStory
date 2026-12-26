package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.Enums.Mood;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What a character does about something the player does (D119). Everything besides {@code to} may be left out.
 *
 * @param item what is meant by a weapon, or what is held or worn
 * @param near so far it is noticed
 * @param seconds so long it has to last before they do something about it
 * @param says one after another, each time the next one; the last one is said again
 * @param again seconds until the next words
 * @param bond so much closer or farther they are to the player then (D176)
 * @param often how often that counts, or how often a present is taken; see {@link #usual}
 * @param does each time words are said
 * @param last once, together with the last words
 */
public record React(
        On to,
        Optional<IdOrTag> item,
        Optional<Double> near,
        Optional<Double> seconds,
        List<String> says,
        Optional<Mood> mood,
        Optional<ResourceLocation> anim,
        Optional<Moves> moves,
        double again,
        Optional<Expr> require,
        double bond,
        Optional<Often> often,
        List<Action> does,
        List<Action> last) {

    /** What is noticed, and what is usually done about it. */
    public enum On {
        WEAPON(true, 7, 0.6, Mood.AFRAID, "hands_up", Moves.BACK),
        AIM(true, 14, 0.2, Mood.AFRAID, "cower", Moves.STAY),
        HOLDS(true, 5, 0.5, Mood.ASKING, "think", Moves.STAY),
        WEARS(true, 7, 0.5, Mood.SURPRISED, "point", Moves.STAY),
        WOUND(true, 7, 0.6, Mood.SAD, "worry", Moves.STAY),
        STARE(true, 5, 3, Mood.ASKING, "look_away", Moves.STAY),
        LIGHT(true, 12, 0.1, Mood.TIRED, "shield_eyes", Moves.STAY),
        SNEAK(true, 6, 0.8, Mood.SLY, "suspicious", Moves.STAY),
        NEAR(true, 4, 0.2, Mood.LIVELY, "nod", Moves.STAY),
        BUMP(false, 2, 0, Mood.ANGRY, "jostled", Moves.STAY),
        HIT(false, 6, 0, Mood.AFRAID, "flinch", Moves.BACK),
        STEALS(false, 12, 0, Mood.ANGRY, "point", Moves.STAY),
        BREAKS(false, 12, 0, Mood.ANGRY, "point", Moves.STAY),
        /** Somebody who has done nothing. */
        KILLS(false, 16, 0, Mood.AFRAID, "hands_up", Moves.BACK),
        /** A monster that was near them. */
        HELPS(false, 12, 0, Mood.HAPPY, "bow", Moves.STAY),
        /** The thing in the hand is given to them with a click. */
        GIFT(false, 6, 0, Mood.HAPPY, "nod", Moves.STAY);

        public final String id = name().toLowerCase(Locale.ROOT);
        /** It goes on for a while; the others happen in a moment. */
        public final boolean lasts;

        public final double near, seconds;
        public final Mood mood;
        public final ResourceLocation anim;
        public final Moves moves;

        On(boolean lasts, double near, double seconds, Mood mood, String anim, Moves moves) {
            this.lasts = lasts;
            this.near = near;
            this.seconds = seconds;
            this.mood = mood;
            this.anim = ResourceLocation.fromNamespaceAndPath("mce", anim);
            this.moves = moves;
        }

        public static final Codec<On> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Moves {
        STAY,
        /** Steps away and keeps looking at the player. */
        BACK,
        FLEE,
        COME;

        public final String id = name().toLowerCase(Locale.ROOT);
        public static final Codec<Moves> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public static final Codec<React> CODEC = StrictCodec.of(RecordCodecBuilder.<React>mapCodec(i -> i.group(
                    req("to", On.CODEC).forGetter(React::to),
                    opt("item", IdOrTag.CODEC).forGetter(React::item),
                    opt("near", Primitives.doubleRange(0.5, 24)).forGetter(React::near),
                    opt("seconds", Primitives.doubleRange(0, 600)).forGetter(React::seconds),
                    opt("says", IndexedListCodec.of(Primitives.TEXT_KEY), List.<String>of())
                            .forGetter(React::says),
                    opt("mood", Mood.CODEC).forGetter(React::mood),
                    opt("anim", Primitives.ID).forGetter(React::anim),
                    opt("moves", Moves.CODEC).forGetter(React::moves),
                    opt("again", Primitives.doubleRange(0, 3600), 6.0).forGetter(React::again),
                    opt("require", ExprCodec.CODEC).forGetter(React::require),
                    opt("bond", Primitives.doubleRange(-Camp.CLOSE, Camp.CLOSE), 0.0)
                            .forGetter(React::bond),
                    opt("often", Often.CODEC).forGetter(React::often),
                    opt("do", IndexedListCodec.of(Action.CODEC), List.<Action>of())
                            .forGetter(React::does),
                    opt("last", IndexedListCodec.of(Action.CODEC), List.<Action>of())
                            .forGetter(React::last))
            .apply(i, React::new)));

    /** What goes on for a while and presents count once a day, a deed each time. */
    public Often usual() {
        return often.orElse(to.lasts || to == On.GIFT ? Often.DAY : Often.ALWAYS);
    }

    public double reach() {
        return near.orElse(to.near);
    }
}
