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
 * A screen that shows what a camera elsewhere sees (D285): now, or what has happened before it. Somebody may be seen in it
 * who is not there.
 *
 * @param at where the screen stands
 * @param turn where one looks when one looks at it
 * @param look how the screen is built, as {@link Gun#look}; {@code none} leaves only the picture
 * @param eye where the camera hangs
 * @param aim what it looks at
 * @param live it shows what is there now; else the last time somebody was there
 * @param length so many seconds are kept of it
 * @param npc who is seen only in the picture
 * @param way where they are, one place after another; now, they go on while nobody looks at the screen
 * @param looks seconds of looking until {@code then} runs; of a recording it is its end, when it is 0
 */
public record Tape(
        boolean off,
        String called,
        V3 at,
        Optional<String> anchor,
        double turn,
        String look,
        V3 eye,
        V3 aim,
        boolean live,
        double length,
        Tone tone,
        Optional<ResourceLocation> npc,
        List<V3> way,
        Optional<ResourceLocation> anim,
        double looks,
        List<Action> then)
        implements Power {
    public static final String NONE = "none";

    public enum Tone {
        GREY("grey"),
        GREEN("green"),
        COLOR("color");

        public static final Codec<Tone> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Tone(String id) {
            this.id = id;
        }
    }

    @Override
    public String type() {
        return "tape";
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
    public double reach() {
        return 0;
    }

    @Override
    public boolean own() {
        return true;
    }

    @Override
    public void look(Seen s) {
        if (!off && eye.equals(aim)) s.error("aim", "tape_blind", "the camera has to look at another place than its own");
        npc.ifPresent(n -> {
            s.npc("npc", n);
            anim.ifPresent(a -> s.anim("anim", n, a));
        });
        if (!off && npc.isPresent() && way.isEmpty()) s.error("way", "tape_nowhere", "nobody knows where they are seen");
        s.actions("then", then);
    }

    static final MapCodec<Tape> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("off", Codec.BOOL, false).forGetter(Tape::off),
                    opt("name", Codec.STRING, "").forGetter(Tape::called),
                    opt("at", V3.CODEC, V3.ZERO).forGetter(Tape::at),
                    opt("anchor", Primitives.ANCHOR).forGetter(Tape::anchor),
                    opt("turn", Primitives.doubleRange(-360, 360), 0.0).forGetter(Tape::turn),
                    opt("look", Gun.LOOK, "television").forGetter(Tape::look),
                    opt("eye", V3.CODEC, new V3(0, 3, 0)).forGetter(Tape::eye),
                    opt("aim", V3.CODEC, new V3(6, 1, 0)).forGetter(Tape::aim),
                    opt("live", Codec.BOOL, true).forGetter(Tape::live),
                    opt("length", Primitives.doubleRange(4, 120), 20.0).forGetter(Tape::length),
                    opt("tone", Tone.CODEC, Tone.GREY).forGetter(Tape::tone),
                    opt("npc", Primitives.ID).forGetter(Tape::npc),
                    opt("way", IndexedListCodec.of(V3.CODEC, 0, 16), List.<V3>of()).forGetter(Tape::way),
                    opt("anim", Primitives.ID).forGetter(Tape::anim),
                    opt("looks", Primitives.doubleRange(0, 120), 0.0).forGetter(Tape::looks),
                    opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Tape::then))
            .apply(i, Tape::new));
}
