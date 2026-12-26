package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;

/**
 * What a character begins with towards the player, and what its feelings are called (D176).
 *
 * @param start how close they are before anything has happened, 0 to {@link Camp#CLOSE}
 * @param steps the names, the lowest first; without them those of the mod
 */
public record Ties(double start, List<Step> steps) {
    /** @param from so close this name begins */
    public record Step(double from, String name) {
        static final Codec<Step> CODEC = StrictCodec.of(RecordCodecBuilder.<Step>mapCodec(i -> i.group(
                        opt("from", Primitives.doubleRange(0, Camp.CLOSE), 0.0).forGetter(Step::from),
                        req("name", Primitives.TEXT_KEY).forGetter(Step::name))
                .apply(i, Step::new)));
    }

    /** Where the usual names begin. */
    private static final double[] FROM = {0, 1, 25, 50, 80};

    private static final List<Step> USUAL = java.util.stream.IntStream.range(0, FROM.length)
            .mapToObj(i -> new Step(FROM[i], "mce.play.bond." + i))
            .toList();

    public static final Ties NONE = new Ties(0, List.of());

    static final Codec<Ties> CODEC = StrictCodec.of(RecordCodecBuilder.<Ties>mapCodec(i -> i.group(
                    opt("start", Primitives.doubleRange(0, Camp.CLOSE), 0.0).forGetter(Ties::start),
                    opt("names", IndexedListCodec.of(Step.CODEC, 0, 12), List.<Step>of())
                            .forGetter(Ties::steps))
            .apply(i, Ties::new)));

    public List<Step> names() {
        return steps.isEmpty() ? USUAL : steps;
    }

    /** What it is called to be so close. */
    public String called(double much) {
        Step best = null;
        for (Step s : names()) if (best == null || s.from <= much && s.from >= best.from) best = s;
        return best.name;
    }
}
