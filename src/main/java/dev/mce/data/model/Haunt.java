package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A place that is not at rest (D284): doors slam, chests open, pictures fall, things fly, somebody knocks in the wall.
 *
 * @param does what may happen; empty: everything
 * @param every seconds between two of them; 0: each of them once, one after another, then it is over
 * @param grows they come more and more often
 * @param things what flies about; empty: books and bottles
 * @param harm half hearts of a thing that meets a player
 */
public record Haunt(
        boolean off,
        String called,
        V3 at,
        Optional<String> anchor,
        double radius,
        List<Deed> does,
        double every,
        boolean grows,
        List<ResourceLocation> things,
        double harm,
        double lasts,
        List<Action> then)
        implements Power {
    public enum Deed {
        DOORS("doors"),
        CHESTS("chests"),
        PICTURES("pictures"),
        THINGS("things"),
        LAMPS("lamps"),
        KNOCKS("knocks"),
        STEPS("steps"),
        WHISPERS("whispers");

        public static final Codec<Deed> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Deed(String id) {
            this.id = id;
        }
    }

    @Override
    public String type() {
        return "haunt";
    }

    @Override
    public double seconds() {
        return 0;
    }

    @Override
    public double reach() {
        return radius;
    }

    public List<Deed> deeds() {
        return does.isEmpty() ? List.of(Deed.values()) : does;
    }

    @Override
    public void look(Seen s) {
        things.forEach(t -> s.item("things", t));
        s.actions("then", then);
    }

    static final MapCodec<Haunt> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("off", Codec.BOOL, false).forGetter(Haunt::off),
                    opt("name", Codec.STRING, "").forGetter(Haunt::called),
                    opt("at", V3.CODEC, V3.ZERO).forGetter(Haunt::at),
                    opt("anchor", Primitives.ANCHOR).forGetter(Haunt::anchor),
                    opt("radius", Primitives.doubleRange(2, 32), 10.0).forGetter(Haunt::radius),
                    opt("does", IndexedListCodec.of(Deed.CODEC, 0, 8), List.<Deed>of()).forGetter(Haunt::does),
                    opt("every", Primitives.doubleRange(0, 600), 12.0).forGetter(Haunt::every),
                    opt("grows", Codec.BOOL, false).forGetter(Haunt::grows),
                    opt("things", IndexedListCodec.of(Primitives.ID, 0, 16), List.<ResourceLocation>of()).forGetter(Haunt::things),
                    opt("harm", Primitives.doubleRange(0, 20), 0.0).forGetter(Haunt::harm),
                    opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Haunt::lasts),
                    opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Haunt::then))
            .apply(i, Haunt::new));
}
