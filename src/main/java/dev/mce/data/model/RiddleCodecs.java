package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Codecs of {@link Riddle}. */
final class RiddleCodecs {
    private static final Codec<Riddle.Beams.Spot> SPOT = StrictCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
                    req("pos", V3.CODEC).forGetter(Riddle.Beams.Spot::pos),
                    opt("turn", Codec.DOUBLE, 0.0).forGetter(Riddle.Beams.Spot::turn))
            .apply(i, Riddle.Beams.Spot::new)));

    private static final Codec<Riddle.Beams.Crystal> CRYSTAL = StrictCodec.of(
            req("pos", V3.CODEC).<Riddle.Beams.Crystal>xmap(Riddle.Beams.Crystal::new, Riddle.Beams.Crystal::pos));

    private static final Codec<String> SHADE = Codec.STRING.validate(s -> Shade.is(s)
            ? com.mojang.serialization.DataResult.success(s)
            : com.mojang.serialization.DataResult.error(() -> "no picture of a shadow: " + s));

    private static final Codec<Riddle.Unearth.Tag> TAG = StrictCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
                    req("at", IndexedListCodec.of(Primitives.doubleRange(0, 1), 2, 2)).forGetter(Riddle.Unearth.Tag::at),
                    opt("text", Primitives.TEXT_KEY).forGetter(Riddle.Unearth.Tag::text),
                    opt("do", NESTED, List.<Action>of()).forGetter(Riddle.Unearth.Tag::actions))
            .apply(i, Riddle.Unearth.Tag::new)));

    private RiddleCodecs() {}

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "beams",
                        RecordCodecBuilder.<Riddle.Beams>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Riddle.Beams::on),
                                        opt("name", Codec.STRING, "").forGetter(Riddle.Beams::name),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Riddle.Beams::anchor),
                                        opt("from", SPOT, new Riddle.Beams.Spot(V3.ZERO, 0))
                                                .forGetter(Riddle.Beams::from),
                                        opt("mirrors", IndexedListCodec.of(SPOT, 0, 24), List.<Riddle.Beams.Spot>of())
                                                .forGetter(Riddle.Beams::mirrors),
                                        opt(
                                                        "crystals",
                                                        IndexedListCodec.of(CRYSTAL, 0, 12),
                                                        List.<Riddle.Beams.Crystal>of())
                                                .forGetter(Riddle.Beams::crystals),
                                        opt("color", Primitives.COLOR_RGB, 0xFFE08A)
                                                .forGetter(Riddle.Beams::color),
                                        opt("solved", NESTED, List.<Action>of()).forGetter(Riddle.Beams::solved))
                                .apply(i, Riddle.Beams::new)))
                .add(
                        "lock",
                        RecordCodecBuilder.<Riddle.Lock>mapCodec(i -> i.group(
                                        opt("level", Primitives.intRange(1, 5), 2)
                                                .forGetter(Riddle.Lock::level),
                                        opt("picks", Primitives.intRange(1, 99), 3)
                                                .forGetter(Riddle.Lock::picks),
                                        opt("item", Primitives.ID).forGetter(Riddle.Lock::item),
                                        opt("solved", NESTED, List.<Action>of()).forGetter(Riddle.Lock::solved),
                                        opt("lost", NESTED, List.<Action>of()).forGetter(Riddle.Lock::lost))
                                .apply(i, Riddle.Lock::new)))
                .add(
                        "melody",
                        RecordCodecBuilder.<Riddle.Melody>mapCodec(i -> i.group(
                                        req("notes", IndexedListCodec.of(Primitives.intRange(1, 8), 1, 32))
                                                .forGetter(Riddle.Melody::notes),
                                        opt("sound", Codec.STRING, "minecraft:block.note_block.harp")
                                                .forGetter(Riddle.Melody::sound),
                                        opt("pace", Primitives.intRange(2, 60), 9)
                                                .forGetter(Riddle.Melody::pace),
                                        opt("tries", Primitives.intRange(0, 99), 0)
                                                .forGetter(Riddle.Melody::tries),
                                        opt("solved", NESTED, List.<Action>of()).forGetter(Riddle.Melody::solved),
                                        opt("lost", NESTED, List.<Action>of()).forGetter(Riddle.Melody::lost))
                                .apply(i, Riddle.Melody::new)))
                .add(
                        "shadow",
                        RecordCodecBuilder.<Riddle.Shadow>mapCodec(i -> i.group(
                                        req("pictures", IndexedListCodec.of(SHADE, 1, 2)).forGetter(Riddle.Shadow::pictures),
                                        opt("block", ResourceLocation.CODEC, Riddle.Shadow.PLANKS).forGetter(Riddle.Shadow::block),
                                        opt("hint", Codec.BOOL, true).forGetter(Riddle.Shadow::hint),
                                        opt("solved", NESTED, List.<Action>of()).forGetter(Riddle.Shadow::solved))
                                .apply(i, Riddle.Shadow::new)))
                .add(
                        "unearth",
                        RecordCodecBuilder.<Riddle.Unearth>mapCodec(i -> i.group(
                                        req("item", Primitives.ID).forGetter(Riddle.Unearth::item),
                                        opt("cover", ResourceLocation.CODEC, Riddle.Unearth.DIRT).forGetter(Riddle.Unearth::cover),
                                        opt("tags", IndexedListCodec.of(TAG, 0, 6), List.<Riddle.Unearth.Tag>of()).forGetter(Riddle.Unearth::tags),
                                        opt("solved", NESTED, List.<Action>of()).forGetter(Riddle.Unearth::solved))
                                .apply(i, Riddle.Unearth::new)))
                .add(
                        "rune",
                        RecordCodecBuilder.<Riddle.Rune>mapCodec(i -> i.group(
                                        opt(
                                                        "shape",
                                                        Primitives.enumOf(Riddle.Rune.Shape.values(), s -> s.id),
                                                        Riddle.Rune.Shape.CIRCLE)
                                                .forGetter(Riddle.Rune::shape),
                                        opt("drawing", IndexedListCodec.of(Codec.DOUBLE, 0, 256), List.<Double>of())
                                                .forGetter(Riddle.Rune::drawing),
                                        opt("hint", Codec.BOOL, true).forGetter(Riddle.Rune::hint),
                                        opt("tries", Primitives.intRange(0, 99), 0)
                                                .forGetter(Riddle.Rune::tries),
                                        opt("solved", NESTED, List.<Action>of()).forGetter(Riddle.Rune::solved),
                                        opt("lost", NESTED, List.<Action>of()).forGetter(Riddle.Rune::lost))
                                .apply(i, Riddle.Rune::new)));
    }
}
