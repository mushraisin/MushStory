package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;

/** Codecs of {@link Horror} and {@link Dream}. */
final class HorrorCodecs {
    private HorrorCodecs() {}

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "lights",
                        RecordCodecBuilder.<Horror.Lights>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Horror.Lights::on),
                                        opt("name", Codec.STRING, "").forGetter(Horror.Lights::name),
                                        opt("how", Horror.Way.CODEC, Horror.Way.FLICKER)
                                                .forGetter(Horror.Lights::how),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Horror.Lights::anchor),
                                        opt("pos", V3.CODEC).forGetter(Horror.Lights::pos),
                                        opt("radius", Primitives.doubleRange(1, 64), 16.0)
                                                .forGetter(Horror.Lights::radius),
                                        opt("seconds", Primitives.doubleRange(0, 120), 2.0)
                                                .forGetter(Horror.Lights::seconds),
                                        opt("stay", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Horror.Lights::stay),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Horror.Lights::then))
                                .apply(i, Horror.Lights::new)))
                .add(
                        "scare",
                        RecordCodecBuilder.<Horror.Scare>mapCodec(i -> i.group(
                                        opt("npc", Primitives.ID).forGetter(Horror.Scare::npc),
                                        opt("anim", Primitives.ID).forGetter(Horror.Scare::anim),
                                        opt("sound", Primitives.ID).forGetter(Horror.Scare::sound),
                                        opt("power", Primitives.doubleRange(0, 1), 0.8)
                                                .forGetter(Horror.Scare::power),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Horror.Scare::then))
                                .apply(i, Horror.Scare::new)))
                .add(
                        "dream",
                        RecordCodecBuilder.<Dream>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Dream::on),
                                        opt("kind", Dream.Kind.CODEC, Dream.Kind.DREAM)
                                                .forGetter(Dream::kind),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Dream::anchor),
                                        opt("pos", V3.CODEC).forGetter(Dream::pos),
                                        opt("far", Primitives.doubleRange(4, 256), 30.0)
                                                .forGetter(Dream::far),
                                        opt("gravity", Primitives.doubleRange(0.05, 3))
                                                .forGetter(Dream::gravity),
                                        opt("speed", Primitives.doubleRange(0.1, 3))
                                                .forGetter(Dream::speed),
                                        opt("look", Enums.Look.CODEC).forGetter(Dream::look),
                                        opt("floating", Codec.BOOL).forGetter(Dream::floating),
                                        opt("seconds", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Dream::seconds),
                                        opt("back", Codec.BOOL, true).forGetter(Dream::back),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Dream::then))
                                .apply(i, Dream::new)));
    }
}
