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

/** Codecs of {@link Inner}. */
final class InnerCodecs {
    private InnerCodecs() {}

    private static final Codec<Inner.Vision> VISION =
            StrictCodec.of(RecordCodecBuilder.<Inner.Vision>mapCodec(i -> i.group(
                            req("kind", Inner.Ghost.CODEC).forGetter(Inner.Vision::kind),
                            opt("from", Primitives.intRange(0, 100), 40).forGetter(Inner.Vision::from),
                            opt("every", Primitives.doubleRange(2, 600), 15.0).forGetter(Inner.Vision::every),
                            opt("text", Primitives.TEXT_KEY).forGetter(Inner.Vision::text),
                            opt("npc", Primitives.ID).forGetter(Inner.Vision::npc),
                            opt("sound", Primitives.ID).forGetter(Inner.Vision::sound),
                            opt("do", NESTED, List.<Action>of()).forGetter(Inner.Vision::actions))
                    .apply(i, Inner.Vision::new)));

    private static final Codec<Wounds.Cure> CURE = StrictCodec.of(RecordCodecBuilder.<Wounds.Cure>mapCodec(i -> i.group(
                    req("item", Primitives.ID).forGetter(Wounds.Cure::item),
                    opt("part", Wounds.Part.CODEC).forGetter(Wounds.Cure::part),
                    opt("kind", Wounds.Kind.CODEC).forGetter(Wounds.Cure::kind),
                    opt("way", Wounds.Way.CODEC, Wounds.Way.HOLD).forGetter(Wounds.Cure::way),
                    opt("seconds", Primitives.doubleRange(0.5, 60), 3.0).forGetter(Wounds.Cure::seconds),
                    opt("power", Primitives.intRange(0, Wounds.WORST), Wounds.WORST)
                            .forGetter(Wounds.Cure::power),
                    opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Wounds.Cure::lasts),
                    opt("clean", Codec.BOOL, false).forGetter(Wounds.Cure::clean),
                    opt("numb", Codec.BOOL, false).forGetter(Wounds.Cure::numb),
                    opt("calm", Primitives.intRange(0, 100), 0).forGetter(Wounds.Cure::calm),
                    opt("hearts", Primitives.intRange(0, 40), 0).forGetter(Wounds.Cure::hearts),
                    opt("potion", Primitives.ID).forGetter(Wounds.Cure::potion),
                    opt("time", Primitives.doubleRange(1, 3600), 60.0).forGetter(Wounds.Cure::time),
                    opt("then", NESTED, List.<Action>of()).forGetter(Wounds.Cure::then))
            .apply(i, Wounds.Cure::new)));

    private static final Codec<Wounds.Harm> HARM = StrictCodec.of(RecordCodecBuilder.<Wounds.Harm>mapCodec(i -> i.group(
                    req("by", Primitives.ID).forGetter(Wounds.Harm::by),
                    opt("kind", Wounds.Kind.CODEC, Wounds.Kind.CUT).forGetter(Wounds.Harm::kind),
                    opt("part", Wounds.Part.CODEC).forGetter(Wounds.Harm::part),
                    opt("power", Primitives.intRange(1, Wounds.WORST), 2).forGetter(Wounds.Harm::power),
                    opt("chance", Primitives.doubleRange(0, 1), 0.5).forGetter(Wounds.Harm::chance))
            .apply(i, Wounds.Harm::new)));

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "fear",
                        RecordCodecBuilder.<Inner.Fear>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Inner.Fear::on),
                                        opt("add", Primitives.doubleRange(-100, 100), 0.0)
                                                .forGetter(Inner.Fear::add),
                                        opt("rise", Primitives.doubleRange(0, 3600), 60.0)
                                                .forGetter(Inner.Fear::rise),
                                        opt("calm", Primitives.doubleRange(0, 3600), 25.0)
                                                .forGetter(Inner.Fear::calm),
                                        opt("npc", Primitives.ID).forGetter(Inner.Fear::npc),
                                        opt("monsters", Codec.BOOL, true).forGetter(Inner.Fear::monsters),
                                        opt("visions", IndexedListCodec.of(VISION, 0, 16), List.<Inner.Vision>of())
                                                .forGetter(Inner.Fear::visions),
                                        opt("meter", Codec.BOOL, false).forGetter(Inner.Fear::meter),
                                        opt("full", NESTED, List.<Action>of()).forGetter(Inner.Fear::full))
                                .apply(i, Inner.Fear::new)))
                .add(
                        "wounds",
                        RecordCodecBuilder.<Wounds>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Wounds::on),
                                        opt("hurt", Wounds.Part.CODEC).forGetter(Wounds::hurt),
                                        opt("power", Primitives.intRange(1, Wounds.WORST), 2)
                                                .forGetter(Wounds::power),
                                        opt("kind", Wounds.Kind.CODEC, Wounds.Kind.CUT)
                                                .forGetter(Wounds::kind),
                                        opt("heal", Wounds.Part.CODEC).forGetter(Wounds::heal),
                                        opt("hits", Codec.BOOL, false).forGetter(Wounds::hits),
                                        opt("falls", Codec.BOOL, false).forGetter(Wounds::falls),
                                        opt("burns", Codec.BOOL, false).forGetter(Wounds::burns),
                                        opt("harms", IndexedListCodec.of(HARM, 0, 32), List.<Wounds.Harm>of())
                                                .forGetter(Wounds::harms),
                                        opt("chance", Primitives.doubleRange(0, 5), 1.0)
                                                .forGetter(Wounds::chance),
                                        opt("mend", Primitives.doubleRange(0, 86400), 0.0)
                                                .forGetter(Wounds::mend),
                                        opt("cures", IndexedListCodec.of(CURE, 0, 32), List.<Wounds.Cure>of())
                                                .forGetter(Wounds::cures),
                                        opt("kit", Codec.BOOL, true).forGetter(Wounds::kit),
                                        opt("meter", Codec.BOOL, true).forGetter(Wounds::meter),
                                        opt("healed", NESTED, List.<Action>of()).forGetter(Wounds::healed))
                                .apply(i, Wounds::new)))
                .add(
                        "hunger",
                        RecordCodecBuilder.<Hunger>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Hunger::on),
                                        opt("add", Primitives.doubleRange(-100, 100), 0.0)
                                                .forGetter(Hunger::add),
                                        opt("days", Primitives.doubleRange(0, 100), 3.0)
                                                .forGetter(Hunger::days),
                                        opt("heal", Primitives.doubleRange(0, 3600), 20.0)
                                                .forGetter(Hunger::heal),
                                        opt("varied", Codec.BOOL, true).forGetter(Hunger::varied),
                                        opt("warm", Codec.BOOL, true).forGetter(Hunger::warm),
                                        opt("gives", Codec.BOOL, true).forGetter(Hunger::gives),
                                        opt("harm", Codec.BOOL, true).forGetter(Hunger::harm),
                                        opt("hungry", NESTED, List.<Action>of()).forGetter(Hunger::hungry),
                                        opt("empty", NESTED, List.<Action>of()).forGetter(Hunger::empty))
                                .apply(i, Hunger::new)))
                .add("bag", Bag.MAP);
    }
}
