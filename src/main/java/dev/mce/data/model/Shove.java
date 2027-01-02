package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;

/**
 * A blow for things that are {@link Loose} already (D289), away from a place or to it, at once.
 *
 * @param called only the thing with this name; empty: all around
 * @param radius so far it is felt, less and less; a thing with a name feels it wholly
 * @param speed blocks a second right at the place
 * @param pull to the place, not away from it
 * @param lift so much of it goes up as well
 * @param puff dust and a sound
 */
public record Shove(
        String called, V3 at, Optional<String> anchor, double radius, double speed, boolean pull, double lift, boolean puff)
        implements Power {
    @Override
    public String type() {
        return "shove";
    }

    @Override
    public boolean off() {
        return false;
    }

    @Override
    public double seconds() {
        return 0;
    }

    @Override
    public double lasts() {
        return 0;
    }

    @Override
    public List<Action> then() {
        return List.of();
    }

    @Override
    public double reach() {
        return radius;
    }

    @Override
    public void look(Seen s) {}

    static final MapCodec<Shove> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("name", Codec.STRING, "").forGetter(Shove::called),
                    opt("at", V3.CODEC, V3.ZERO).forGetter(Shove::at),
                    opt("anchor", Primitives.ANCHOR).forGetter(Shove::anchor),
                    opt("radius", Primitives.doubleRange(1, 64), 8.0).forGetter(Shove::radius),
                    opt("speed", Primitives.doubleRange(0.5, 40), 10.0).forGetter(Shove::speed),
                    opt("pull", Codec.BOOL, false).forGetter(Shove::pull),
                    opt("lift", Primitives.doubleRange(0, 1), 0.3).forGetter(Shove::lift),
                    opt("puff", Codec.BOOL, true).forGetter(Shove::puff))
            .apply(i, Shove::new));
}
