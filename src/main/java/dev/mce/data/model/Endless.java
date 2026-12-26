package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A corridor that is longer than it is (D114): whoever has gone through it stands in the next one, which is a little
 * different.
 *
 * @param anchor the middle of the floor where it begins, looking along it; without it the player does
 * @param turn aside from there, in degrees
 * @param size how long, wide and high it is inside; what is left out is measured
 * @param walls it is built of this block; without it one that is there is used
 * @param rounds what the next ones are like; after the last one the way out is there again
 * @param endless they come again and again until the story ends it
 * @param dark the far end is lost in the dark
 */
public record Endless(
        boolean on,
        String name,
        Optional<String> anchor,
        V3 pos,
        double turn,
        Size size,
        Optional<ResourceLocation> walls,
        List<Round> rounds,
        boolean endless,
        boolean dark,
        List<Action> then)
        implements Own {
    public record Size(Optional<Integer> length, Optional<Integer> wide, Optional<Integer> tall) {
        static final com.mojang.serialization.MapCodec<Size> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("long", Codec.intRange(6, 32)).forGetter(Size::length),
                        opt("wide", Codec.intRange(1, 9)).forGetter(Size::wide),
                        opt("tall", Codec.intRange(2, 6)).forGetter(Size::tall))
                .apply(i, Size::new));
    }

    /**
     * One time through it.
     *
     * @param build a saved place: the same corridor, changed by the author
     * @param unlit its lamps are gone
     * @param from this block of it is {@code to} instead
     * @param actions what happens when the player comes into it
     */
    public record Round(
            Optional<ResourceLocation> build,
            boolean unlit,
            Optional<ResourceLocation> from,
            Optional<ResourceLocation> to,
            List<Action> actions) {
        static final Round SAME = new Round(Optional.empty(), false, Optional.empty(), Optional.empty(), List.of());
        static final Round UNLIT = new Round(Optional.empty(), true, Optional.empty(), Optional.empty(), List.of());

        static final Codec<Round> CODEC = StrictCodec.of(RecordCodecBuilder.<Round>mapCodec(i -> i.group(
                        opt("build", Primitives.ID).forGetter(Round::build),
                        opt("unlit", Codec.BOOL, false).forGetter(Round::unlit),
                        opt("from", Primitives.ID).forGetter(Round::from),
                        opt("to", Primitives.ID).forGetter(Round::to),
                        opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Round::actions))
                .apply(i, Round::new)));
    }

    private static final List<Round> USUAL = List.of(Round.SAME, Round.UNLIT, Round.SAME);

    public List<Round> all() {
        return rounds.isEmpty() ? USUAL : rounds;
    }

    @Override
    public String type() {
        return "corridor";
    }

    @Override
    public void look(Seen s) {
        walls.ifPresent(w -> s.item("walls", w));
        for (int i = 0; i < rounds.size(); i++) {
            String at = "rounds[" + i + "].";
            Round r = rounds.get(i);
            if (r.from.isPresent() != r.to.isPresent())
                s.error(at + (r.from.isPresent() ? "to" : "from"), "missing", "two blocks are needed");
            s.actions(at + "do", r.actions);
        }
        s.actions("then", then);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "corridor",
                RecordCodecBuilder.<Endless>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Endless::on),
                                opt("name", Codec.STRING, "").forGetter(Endless::name),
                                opt("anchor", Primitives.ANCHOR).forGetter(Endless::anchor),
                                opt("pos", V3.CODEC, V3.ZERO).forGetter(Endless::pos),
                                opt("turn", Primitives.doubleRange(-360, 360), 0.0)
                                        .forGetter(Endless::turn),
                                Size.CODEC.forGetter(Endless::size),
                                opt("walls", Primitives.ID).forGetter(Endless::walls),
                                opt("rounds", IndexedListCodec.of(Round.CODEC, 0, 32), List.<Round>of())
                                        .forGetter(Endless::rounds),
                                opt("endless", Codec.BOOL, false).forGetter(Endless::endless),
                                opt("dark", Codec.BOOL, true).forGetter(Endless::dark),
                                opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Endless::then))
                        .apply(i, Endless::new)));
    }
}
