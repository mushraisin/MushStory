package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;

/** Codecs of {@link Play}. */
final class PlayCodecs {
    private PlayCodecs() {}

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "skills",
                        RecordCodecBuilder.<Play.Skills>mapCodec(i -> i.group(
                                        opt("dodge", Codec.BOOL, true).forGetter(Play.Skills::dodge),
                                        opt("block", Codec.BOOL, true).forGetter(Play.Skills::block),
                                        opt("power", Primitives.doubleRange(1, 10), 2.0)
                                                .forGetter(Play.Skills::power))
                                .apply(i, Play.Skills::new)))
                .add(
                        "companion",
                        RecordCodecBuilder.<Play.Companion>mapCodec(i -> i.group(
                                        req("npc", Primitives.ID).forGetter(Play.Companion::npc),
                                        opt("health", Primitives.floatRange(1, 1000), 30f)
                                                .forGetter(Play.Companion::health),
                                        opt("damage", Primitives.floatRange(0, 1000), 4f)
                                                .forGetter(Play.Companion::damage),
                                        opt("item", Primitives.ID).forGetter(Play.Companion::item),
                                        opt("orders", Codec.BOOL, true).forGetter(Play.Companion::orders),
                                        opt("lost", NESTED, List.<Action>of()).forGetter(Play.Companion::lost))
                                .apply(i, Play.Companion::new)))
                .add(
                        "companion_stop",
                        RecordCodecBuilder.<Play.CompanionStop>mapCodec(
                                i -> i.group(opt("npc", Primitives.ID).forGetter(Play.CompanionStop::npc))
                                        .apply(i, Play.CompanionStop::new)))
                .add(
                        "duel",
                        RecordCodecBuilder.<Play.Duel>mapCodec(i -> i.group(
                                        req("npc", Primitives.ID).forGetter(Play.Duel::npc),
                                        opt("lives", Primitives.intRange(1, 10), 3)
                                                .forGetter(Play.Duel::lives),
                                        opt("foe", Primitives.intRange(1, 10), 3)
                                                .forGetter(Play.Duel::foe),
                                        opt("time", Primitives.intRange(8, 100), 26)
                                                .forGetter(Play.Duel::time),
                                        opt("item", Primitives.ID).forGetter(Play.Duel::item),
                                        opt("look", Enums.DuelLook.CODEC, Enums.DuelLook.MOON)
                                                .forGetter(Play.Duel::look),
                                        opt("won", NESTED, List.<Action>of()).forGetter(Play.Duel::won),
                                        opt("lost", NESTED, List.<Action>of()).forGetter(Play.Duel::lost))
                                .apply(i, Play.Duel::new)))
                .add("chase", Chase.CODEC.xmap(Play.Run::new, Play.Run::chase))
                .add("boss", Fight.CODEC.xmap(Play.Boss::new, Play.Boss::fight));
    }
}
