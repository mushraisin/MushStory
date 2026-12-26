package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Coloured light (D74, D76): around a character, or a thing of a scene.
 *
 * @param range how many blocks it reaches
 * @param cone how wide it shines forward, in degrees; without it, to all sides
 * @param edge how soft the rim of the cone is, 0 to 1
 * @param haze how much of it is seen in the air
 * @param shadow blocks and bodies stop it
 * @param flicker how restless it is, as a fire, 0 to 1
 */
public record Lamp(
        int color,
        double power,
        double range,
        Optional<Double> cone,
        double edge,
        double haze,
        boolean shadow,
        double flicker) {
    public static final double MOST_POWER = 10;

    public static final Codec<Lamp> CODEC = StrictCodec.of(RecordCodecBuilder.<Lamp>mapCodec(i -> i.group(
                    opt("color", Primitives.COLOR_RGB, 0xFFD9A0).forGetter(Lamp::color),
                    opt("power", Primitives.doubleRange(0, MOST_POWER), 1.0).forGetter(Lamp::power),
                    opt("range", Primitives.doubleRange(1, 48), 8.0).forGetter(Lamp::range),
                    opt("cone", Primitives.doubleRange(5, 170)).forGetter(Lamp::cone),
                    opt("edge", Primitives.doubleRange(0, 1), 0.35).forGetter(Lamp::edge),
                    opt("haze", Primitives.doubleRange(0, 4), 1.0).forGetter(Lamp::haze),
                    opt("shadow", Codec.BOOL, true).forGetter(Lamp::shadow),
                    opt("flicker", Primitives.doubleRange(0, 1), 0.0).forGetter(Lamp::flicker))
            .apply(i, Lamp::new)));

    /** The same lamp, as bright and of the colour a key of a scene says. */
    public Lamp with(double power, int color) {
        return new Lamp(color, power, range, cone, edge, haze, shadow, flicker);
    }

    public static Lamp read(FriendlyByteBuf b) {
        return new Lamp(
                b.readInt(),
                b.readFloat(),
                b.readFloat(),
                b.readBoolean() ? Optional.of((double) b.readFloat()) : Optional.empty(),
                b.readFloat(),
                b.readFloat(),
                b.readBoolean(),
                b.readFloat());
    }

    public void write(FriendlyByteBuf b) {
        b.writeInt(color);
        b.writeFloat((float) power);
        b.writeFloat((float) range);
        b.writeBoolean(cone.isPresent());
        cone.ifPresent(c -> b.writeFloat(c.floatValue()));
        b.writeFloat((float) edge);
        b.writeFloat((float) haze);
        b.writeBoolean(shadow);
        b.writeFloat((float) flicker);
    }
}
