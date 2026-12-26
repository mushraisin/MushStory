package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;

/** Codecs of {@link Own}. */
final class OwnCodecs {
    private OwnCodecs() {}

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "climb",
                        RecordCodecBuilder.<Own.Climb>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Own.Climb::on),
                                        opt("seconds", Primitives.doubleRange(1, 3600), 8.0)
                                                .forGetter(Own.Climb::seconds),
                                        opt("only", Codec.STRING).forGetter(Own.Climb::only))
                                .apply(i, Own.Climb::new)))
                .add(
                        "hook",
                        RecordCodecBuilder.<Own.Hook>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Own.Hook::on),
                                        opt("length", Primitives.doubleRange(3, 64), 20.0)
                                                .forGetter(Own.Hook::length),
                                        opt("pull", Codec.BOOL, true).forGetter(Own.Hook::pull),
                                        opt("only", Codec.STRING).forGetter(Own.Hook::only),
                                        opt("item", Primitives.ID).forGetter(Own.Hook::item))
                                .apply(i, Own.Hook::new)))
                .add(
                        "air",
                        RecordCodecBuilder.<Own.Air>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Own.Air::on),
                                        opt("seconds", Primitives.doubleRange(1, 3600), 30.0)
                                                .forGetter(Own.Air::seconds))
                                .apply(i, Own.Air::new)))
                .add(
                        "current",
                        RecordCodecBuilder.<Own.Current>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Own.Current::on),
                                        opt("name", Codec.STRING, "").forGetter(Own.Current::name),
                                        opt("path", IndexedListCodec.of(V3.CODEC, 0, 256), List.<V3>of())
                                                .forGetter(Own.Current::path),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Own.Current::anchor),
                                        opt("width", Primitives.doubleRange(0.5, 32), 3.0)
                                                .forGetter(Own.Current::width),
                                        opt("power", Primitives.doubleRange(0.1, 20), 3.0)
                                                .forGetter(Own.Current::power),
                                        opt("water", Codec.BOOL, true).forGetter(Own.Current::water))
                                .apply(i, Own.Current::new)))
                .add(
                        "ride",
                        RecordCodecBuilder.<Own.Ride>mapCodec(i -> i.group(
                                        req("path", IndexedListCodec.of(V3.CODEC, 2, 256))
                                                .forGetter(Own.Ride::path),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Own.Ride::anchor),
                                        opt("carrier", Codec.STRING, "minecraft:minecart")
                                                .forGetter(Own.Ride::carrier),
                                        opt("speed", Primitives.doubleRange(0.5, 40), 7.0)
                                                .forGetter(Own.Ride::speed),
                                        opt("width", Primitives.doubleRange(0, 12), 0.0)
                                                .forGetter(Own.Ride::width),
                                        opt("npc", Primitives.ID).forGetter(Own.Ride::npc),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Own.Ride::then))
                                .apply(i, Own.Ride::new)));
    }
}
