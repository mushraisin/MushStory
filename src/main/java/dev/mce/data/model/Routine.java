package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What a character does over and over by itself, for everybody in the world (D221).
 *
 * @param anchor what the places are counted from, else from where they were put
 * @param begins the hour it begins at; together with {@code ends}, else all day long
 */
public record Routine(
        Optional<String> anchor,
        List<Errand.Step> steps,
        double speed,
        Optional<Double> begins,
        Optional<Double> ends) {
    public static final Codec<Routine> CODEC = StrictCodec.of(RecordCodecBuilder.<Routine>mapCodec(i -> i.group(
                    opt("anchor", Primitives.ANCHOR).forGetter(Routine::anchor),
                    opt("steps", IndexedListCodec.of(Errand.Step.CODEC), List.<Errand.Step>of())
                            .forGetter(Routine::steps),
                    opt("speed", Primitives.doubleRange(0.05, 4), 0.6).forGetter(Routine::speed),
                    opt("begins", Primitives.doubleRange(0, 24)).forGetter(Routine::begins),
                    opt("ends", Primitives.doubleRange(0, 24)).forGetter(Routine::ends))
            .apply(i, Routine::new)));

    /** Whether it is done at this hour. */
    public boolean at(double hour) {
        if (steps.isEmpty()) return false;
        if (begins.isEmpty() && ends.isEmpty()) return true;
        return Hour.between(hour, begins.orElse(0.0), ends.orElse(24.0));
    }

    /**
     * Which step is reached after some time nobody has seen.
     *
     * @param took how many ticks each step takes, with the way to it
     * @param from the step that was going on
     * @param passed how many ticks have passed since it began
     */
    public static int after(int[] took, int from, long passed) {
        long all = 0;
        for (int t : took) all += Math.max(1, t);
        if (all == 0) return from;
        passed %= all;
        int i = from;
        while (passed >= Math.max(1, took[i])) {
            passed -= Math.max(1, took[i]);
            i = (i + 1) % took.length;
        }
        return i;
    }

    /** The things in the hands of a character while nothing else is said (D220), and what it has on (D249). */
    public record Held(Optional<ResourceLocation> hand, Optional<ResourceLocation> offhand, List<ResourceLocation> wears) {
        public static final Held NOTHING = new Held(Optional.empty(), Optional.empty(), List.of());

        public boolean nothing() {
            return hand.isEmpty() && offhand.isEmpty();
        }
    }
}
