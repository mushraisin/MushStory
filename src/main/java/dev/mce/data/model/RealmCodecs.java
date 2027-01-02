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
import net.minecraft.resources.ResourceLocation;

/** Codecs of {@link Realm}. */
final class RealmCodecs {
    private RealmCodecs() {}

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "time",
                        RecordCodecBuilder.<Realm.Time>mapCodec(i -> i.group(
                                        req("to", Primitives.doubleRange(0, 24)).forGetter(Realm.Time::to),
                                        opt("seconds", Primitives.doubleRange(0, 60), 4.0)
                                                .forGetter(Realm.Time::seconds),
                                        opt("stay", Codec.BOOL).forGetter(Realm.Time::stay),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Realm.Time::then))
                                .apply(i, Realm.Time::new)))
                .add(
                        "loop",
                        RecordCodecBuilder.<Realm.Loop>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Realm.Loop::on),
                                        opt("name", Codec.STRING, "").forGetter(Realm.Loop::name),
                                        opt("from", Primitives.doubleRange(0, 24))
                                                .forGetter(Realm.Loop::from),
                                        opt("to", Primitives.doubleRange(0, 24), 0.0)
                                                .forGetter(Realm.Loop::to),
                                        opt("pos", V3.CODEC).forGetter(Realm.Loop::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Realm.Loop::anchor),
                                        opt("death", Codec.BOOL, true).forGetter(Realm.Loop::death),
                                        opt("items", Codec.BOOL, true).forGetter(Realm.Loop::items),
                                        opt("world", Codec.BOOL, true).forGetter(Realm.Loop::world),
                                        opt("forget", IndexedListCodec.of(Primitives.ID), List.<ResourceLocation>of())
                                                .forGetter(Realm.Loop::forget),
                                        opt("again", NESTED, List.<Action>of()).forGetter(Realm.Loop::again))
                                .apply(i, Realm.Loop::new)))
                .add(
                        "twin",
                        RecordCodecBuilder.<Realm.Twin>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Realm.Twin::on),
                                        opt("name", Codec.STRING, "").forGetter(Realm.Twin::name),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Realm.Twin::anchor),
                                        opt("other", Primitives.ANCHOR).forGetter(Realm.Twin::other),
                                        opt("radius", Primitives.doubleRange(2, 512), 32.0)
                                                .forGetter(Realm.Twin::radius),
                                        opt("key", Codec.BOOL, true).forGetter(Realm.Twin::key),
                                        opt("look", Enums.Look.CODEC).forGetter(Realm.Twin::look),
                                        opt("swap", Codec.BOOL, false).forGetter(Realm.Twin::swap))
                                .apply(i, Realm.Twin::new)))
                .add(
                        "build",
                        RecordCodecBuilder.<Realm.Build>mapCodec(i -> i.group(
                                        req("build", Primitives.ID).forGetter(Realm.Build::build),
                                        opt("pos", V3.CODEC, V3.ZERO).forGetter(Realm.Build::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Realm.Build::anchor),
                                        opt("seconds", Primitives.doubleRange(0, 60), 3.0)
                                                .forGetter(Realm.Build::seconds),
                                        opt("how", Realm.How.CODEC, Realm.How.RISE)
                                                .forGetter(Realm.Build::how),
                                        opt("air", Codec.BOOL, true).forGetter(Realm.Build::air),
                                        opt("gone", Codec.BOOL, false).forGetter(Realm.Build::gone),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Realm.Build::then))
                                .apply(i, Realm.Build::new)))
                .add(
                        "disaster",
                        RecordCodecBuilder.<Realm.Disaster>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Realm.Disaster::on),
                                        opt("kind", Realm.Kind.CODEC, Realm.Kind.STORM)
                                                .forGetter(Realm.Disaster::kind),
                                        opt("power", Primitives.doubleRange(0, 1), 0.7)
                                                .forGetter(Realm.Disaster::power),
                                        opt("seconds", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Realm.Disaster::seconds),
                                        opt("harm", Codec.BOOL, false).forGetter(Realm.Disaster::harm),
                                        opt("covers", Primitives.intRange(0, 7), 0)
                                                .forGetter(Realm.Disaster::covers),
                                        opt("stays", Codec.BOOL, false).forGetter(Realm.Disaster::stays),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Realm.Disaster::then))
                                .apply(i, Realm.Disaster::new)));
    }
}
