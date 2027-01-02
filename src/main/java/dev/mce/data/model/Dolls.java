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
 * Many figures that stand still while one looks at them (D286). Each player sees their own: those at their back have turned.
 *
 * @param points where they stand
 * @param turn where they look at first
 * @param npc what they look like
 * @param material a block they are made of; without it they look like the character
 * @param poses animations whose middle they hold, one after another
 * @param turns what of them turns to the player
 * @param shifts they take another pose, too
 * @param near so many blocks they come nearer, a step each time
 * @param count so many times a player has to see that they have moved until {@code then} runs; 0 never
 */
public record Dolls(
        boolean off,
        String called,
        List<V3> points,
        Optional<String> anchor,
        double turn,
        Optional<ResourceLocation> npc,
        Optional<ResourceLocation> material,
        List<ResourceLocation> poses,
        Turns turns,
        boolean shifts,
        double near,
        int count,
        double lasts,
        List<Action> then)
        implements Power {
    public enum Turns {
        HEAD("head"),
        BODY("body"),
        NOT("not");

        public static final Codec<Turns> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Turns(String id) {
            this.id = id;
        }
    }

    @Override
    public String type() {
        return "dolls";
    }

    @Override
    public V3 at() {
        return points.isEmpty() ? V3.ZERO : points.getFirst();
    }

    @Override
    public double seconds() {
        return 0;
    }

    @Override
    public double reach() {
        return points.stream().mapToDouble(p -> Math.sqrt(Math.pow(p.x() - at().x(), 2) + Math.pow(p.y() - at().y(), 2) + Math.pow(p.z() - at().z(), 2))).max().orElse(0);
    }

    @Override
    public boolean own() {
        return true;
    }

    @Override
    public void look(Seen s) {
        if (!off && points.isEmpty()) s.error("points", "dolls_nowhere", "at least one place");
        if (!off && npc.isEmpty()) s.error("npc", "dolls_nobody", "nobody knows what they look like");
        npc.ifPresent(n -> {
            s.npc("npc", n);
            for (ResourceLocation p : poses) s.anim("poses", n, p);
        });
        material.ifPresent(m -> s.item("material", m));
        s.actions("then", then);
    }

    static final MapCodec<Dolls> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("off", Codec.BOOL, false).forGetter(Dolls::off),
                    opt("name", Codec.STRING, "").forGetter(Dolls::called),
                    opt("points", IndexedListCodec.of(V3.CODEC, 0, 32), List.<V3>of()).forGetter(Dolls::points),
                    opt("anchor", Primitives.ANCHOR).forGetter(Dolls::anchor),
                    opt("turn", Primitives.doubleRange(-360, 360), 0.0).forGetter(Dolls::turn),
                    opt("npc", Primitives.ID).forGetter(Dolls::npc),
                    opt("material", Primitives.ID).forGetter(Dolls::material),
                    opt("poses", IndexedListCodec.of(Primitives.ID, 0, 16), List.<ResourceLocation>of()).forGetter(Dolls::poses),
                    opt("turns", Turns.CODEC, Turns.HEAD).forGetter(Dolls::turns),
                    opt("shifts", Codec.BOOL, false).forGetter(Dolls::shifts),
                    opt("near", Primitives.doubleRange(0, 16), 0.0).forGetter(Dolls::near),
                    opt("count", Codec.intRange(0, 100), 0).forGetter(Dolls::count),
                    opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Dolls::lasts),
                    opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Dolls::then))
            .apply(i, Dolls::new));
}
