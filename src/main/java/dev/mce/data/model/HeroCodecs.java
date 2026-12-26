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

/** Codecs of {@link Hero}. */
final class HeroCodecs {
    private HeroCodecs() {}

    static final Codec<Hero.Thing> THING = StrictCodec.of(RecordCodecBuilder.<Hero.Thing>mapCodec(i -> i.group(
                    req("item", Primitives.ID).forGetter(Hero.Thing::item),
                    opt("count", Primitives.intRange(1, 6400), 1).forGetter(Hero.Thing::count))
            .apply(i, Hero.Thing::new)));

    private static final Codec<Hero.One> ONE = StrictCodec.of(RecordCodecBuilder.<Hero.One>mapCodec(i -> i.group(
                    req("hero", Codec.STRING).forGetter(Hero.One::hero),
                    opt("about", Codec.STRING).forGetter(Hero.One::about),
                    opt("doing", Primitives.ID).forGetter(Hero.One::doing),
                    opt("near", Primitives.ID).forGetter(Hero.One::near),
                    opt("taken", Primitives.ID).forGetter(Hero.One::taken),
                    opt("pos", V3.CODEC).forGetter(Hero.One::pos),
                    opt("anchor", Primitives.ANCHOR).forGetter(Hero.One::anchor),
                    opt("items", IndexedListCodec.of(THING), List.<Hero.Thing>of())
                            .forGetter(Hero.One::items),
                    opt("health", Primitives.intRange(1, 200), 20).forGetter(Hero.One::health),
                    opt("speed", Primitives.doubleRange(0.1, 4), 1.0).forGetter(Hero.One::speed),
                    opt("power", Primitives.doubleRange(0, 20), 1.0).forGetter(Hero.One::power),
                    opt("can", NESTED, List.<Action>of()).forGetter(Hero.One::can))
            .apply(i, Hero.One::new)));

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "heroes",
                RecordCodecBuilder.<Hero.Heroes>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Hero.Heroes::on),
                                opt("cast", IndexedListCodec.of(ONE, 0, 8), List.<Hero.One>of())
                                        .forGetter(Hero.Heroes::cast),
                                opt("as", Codec.STRING).forGetter(Hero.Heroes::as),
                                opt("offer", IndexedListCodec.of(Codec.STRING, 0, 8))
                                        .forGetter(Hero.Heroes::offer),
                                opt("open", Hero.Open.CODEC, Hero.Open.ONCE).forGetter(Hero.Heroes::open),
                                opt("must", Codec.BOOL, false).forGetter(Hero.Heroes::must),
                                opt("seconds", Primitives.doubleRange(0, 3600), 0.0)
                                        .forGetter(Hero.Heroes::seconds),
                                opt("fly", Codec.BOOL, true).forGetter(Hero.Heroes::fly),
                                opt("then", NESTED, List.<Action>of()).forGetter(Hero.Heroes::then))
                        .apply(i, Hero.Heroes::new)));
    }
}
