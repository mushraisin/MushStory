package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * One line of the day of a character (D88): from this hour on they are there and do that.
 *
 * @param at the hour, 0 to 24
 * @param pos in the space of {@code anchor}, or from where they were put
 * @param turn where they look, in degrees from the direction of the anchor
 * @param how what they do with the block that stands there (D118)
 */
public record Hour(
        double at,
        V3 pos,
        Optional<String> anchor,
        Optional<Double> turn,
        Optional<ResourceLocation> anim,
        Optional<ResourceLocation> dialogue,
        double speed,
        Optional<Errand.How> how) {
    public static final Codec<Hour> CODEC = StrictCodec.of(RecordCodecBuilder.<Hour>mapCodec(i -> i.group(
                    req("at", Primitives.doubleRange(0, 24)).forGetter(Hour::at),
                    opt("pos", V3.CODEC, new V3(0, 0, 0)).forGetter(Hour::pos),
                    opt("anchor", Primitives.ANCHOR).forGetter(Hour::anchor),
                    opt("turn", Primitives.doubleRange(-360, 360)).forGetter(Hour::turn),
                    opt("anim", Primitives.ID).forGetter(Hour::anim),
                    opt("dialogue", Primitives.ID).forGetter(Hour::dialogue),
                    opt("speed", Primitives.doubleRange(0.05, 4), 0.6).forGetter(Hour::speed),
                    opt("how", Errand.How.CODEC).forGetter(Hour::how))
            .apply(i, Hour::new)));

    /** The hour of the clock, 0 to 24; a day of the game begins at six. */
    public static double of(long dayTime) {
        return (Math.floorMod(dayTime, 24000L) / 1000.0 + 6) % 24;
    }

    /** The time of the day in ticks for an hour of the clock. */
    public static long ticks(double hour) {
        return Math.floorMod(Math.round((hour - 6) * 1000), 24000L);
    }

    /** Whether {@code now} is between two hours; it may go over midnight. */
    public static boolean between(double now, double from, double to) {
        return from <= to ? now >= from && now < to : now >= from || now < to;
    }

    /** Which line holds now: the last one that has begun, or the last of yesterday. */
    public static int now(List<Hour> day, double hour) {
        int best = -1, late = 0;
        for (int i = 0; i < day.size(); i++) {
            double at = day.get(i).at() % 24;
            if (at <= hour && (best < 0 || at >= day.get(best).at() % 24)) best = i;
            if (at >= day.get(late).at() % 24) late = i;
        }
        return best >= 0 ? best : late;
    }
}
