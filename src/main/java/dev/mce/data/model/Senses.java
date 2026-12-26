package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;

/**
 * A character that keeps watch (D31): it sees in front of itself, hears steps around, grows
 * suspicious, and something happens when it is sure.
 *
 * @param angle how wide it sees, degrees
 * @param notice ticks it takes to be sure about somebody who walks in the middle of its sight
 * @param forget ticks it takes to calm down again
 * @param chase speed of running after the player; without it the watcher stays
 * @param marks whether players see how suspicious it is
 */
public record Senses(
        double sight,
        double angle,
        double hearing,
        int notice,
        int forget,
        Optional<Double> chase,
        boolean marks,
        Optional<Expr> require,
        Optional<Reaction> suspect,
        Optional<Reaction> spot,
        Optional<Reaction> lose,
        Optional<Reaction> caught) {

    /** What the watcher says and what it changes in the story. */
    public record Reaction(Optional<String> text, List<Action> actions) {
        public static final Codec<Reaction> CODEC = StrictCodec.of(RecordCodecBuilder.<Reaction>mapCodec(i -> i.group(
                        opt("text", Primitives.TEXT_KEY).forGetter(Reaction::text),
                        opt("do", IndexedListCodec.of(Action.CODEC), List.<Action>of())
                                .forGetter(Reaction::actions))
                .apply(i, Reaction::new)));
    }

    public static final Codec<Senses> CODEC = StrictCodec.of(RecordCodecBuilder.<Senses>mapCodec(i -> i.group(
                    opt("sight", Primitives.doubleRange(0, 64), 14.0).forGetter(Senses::sight),
                    opt("angle", Primitives.doubleRange(10, 360), 110.0).forGetter(Senses::angle),
                    opt("hearing", Primitives.doubleRange(0, 32), 7.0).forGetter(Senses::hearing),
                    opt("notice", Primitives.intRange(1, 1200), 30).forGetter(Senses::notice),
                    opt("forget", Primitives.intRange(1, 6000), 120).forGetter(Senses::forget),
                    opt("chase", Primitives.doubleRange(0.1, 3)).forGetter(Senses::chase),
                    opt("marks", Codec.BOOL, true).forGetter(Senses::marks),
                    opt("require", ExprCodec.CODEC).forGetter(Senses::require),
                    opt("suspect", Reaction.CODEC).forGetter(Senses::suspect),
                    opt("spot", Reaction.CODEC).forGetter(Senses::spot),
                    opt("lose", Reaction.CODEC).forGetter(Senses::lose),
                    opt("caught", Reaction.CODEC).forGetter(Senses::caught))
            .apply(i, Senses::new)));
}
