package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;

/** Codecs of {@link Show}. */
final class ShowCodecs {
    private ShowCodecs() {}

    private static com.mojang.serialization.MapCodec<Double> part(String name, double usual) {
        return opt(name, dev.mce.data.codec.Primitives.doubleRange(0, 1), usual);
    }

    private static com.mojang.serialization.MapCodec<Double> off(String name) {
        return opt(name, dev.mce.data.codec.Primitives.doubleRange(-1, 1), 0.0);
    }

    /** Written among the others, not in a part of its own. */
    private static final com.mojang.serialization.MapCodec<Show.Hue> HUE = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("tone", Show.Tone.CODEC, Show.Tone.FILM).forGetter(Show.Hue::tone),
                    off("bright").forGetter(Show.Hue::bright),
                    off("contrast").forGetter(Show.Hue::contrast),
                    off("colour").forGetter(Show.Hue::colour),
                    off("warm").forGetter(Show.Hue::warm))
            .apply(i, Show.Hue::new));

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "style",
                        RecordCodecBuilder.<Show.Style>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Show.Style::on),
                                        opt("style", Codec.STRING, "").forGetter(Show.Style::style))
                                .apply(i, Show.Style::new)))
                .add(
                        "belt",
                        RecordCodecBuilder.<Show.Belt>mapCodec(i -> i.group(
                                        opt("look", Show.Kind.CODEC, Show.Kind.GLASS)
                                                .forGetter(Show.Belt::look),
                                        opt("health", Codec.BOOL, true).forGetter(Show.Belt::health),
                                        opt("food", Codec.BOOL, true).forGetter(Show.Belt::food),
                                        opt("items", Codec.BOOL, true).forGetter(Show.Belt::items),
                                        opt("level", Codec.BOOL, true).forGetter(Show.Belt::level),
                                        opt("quiet", Codec.BOOL, false).forGetter(Show.Belt::quiet))
                                .apply(i, Show.Belt::new)))
                .add(
                        "outdoors",
                        RecordCodecBuilder.<Show.Outdoors>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Show.Outdoors::on),
                                        opt("sky", Codec.BOOL, true).forGetter(Show.Outdoors::sky),
                                        part("clouds", 0.42).forGetter(Show.Outdoors::clouds),
                                        part("shadows", 0).forGetter(Show.Outdoors::shadows),
                                        part("glare", 0.6).forGetter(Show.Outdoors::glare),
                                        part("lamps", 1).forGetter(Show.Outdoors::lamps),
                                        part("soft", 1).forGetter(Show.Outdoors::soft),
                                        part("water", 0).forGetter(Show.Outdoors::water),
                                        HUE.forGetter(Show.Outdoors::hue))
                                .apply(i, Show.Outdoors::new)));
    }
}
