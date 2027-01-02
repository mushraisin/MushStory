package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.expr.ExprCodec;

/** The codec of {@link Action}: the plain ones here, the rest in {@link KitCodecs}. */
final class ActionCodecs {
    private ActionCodecs() {}

    static Codec<Action> make() {
        return Standing.add(Power.add(Terrain.add(Mover.add(Happening.add(Defend.add(Paneled.add(Force.add(Ground.add(Chat.add(Errand.add(Handing.add(Lens.add(Endless.add(Glass.add(Unwatched.add(Handlight.add(Hunted.add(
                        Crossing.add(Roles.add(Journey.add(Money.add(Grow.add(Reel.add(Atlas.add(Far.add(Camp.add(ShowCodecs.add(HorrorCodecs.add(InnerCodecs.add(
                                HeroCodecs.add(RealmCodecs.add(RiddleCodecs.add(SleuthCodecs.add(OwnCodecs.add(
                                        PlayCodecs.add(KitCodecs.add(DispatchCodec.<Action>builder("type", Action::type)
                                                .add(
                                                        "set",
                                                        RecordCodecBuilder.<Action.SetVar>mapCodec(i -> i.group(
                                                                        req("var", Primitives.ID)
                                                                                .forGetter(Action.SetVar::var),
                                                                        opt("op", Enums.SetOp.CODEC, Enums.SetOp.ASSIGN)
                                                                                .forGetter(Action.SetVar::op),
                                                                        req("value", ExprCodec.CODEC)
                                                                                .forGetter(Action.SetVar::value))
                                                                .apply(i, Action.SetVar::new)))
                                                .add(
                                                        "give",
                                                        RecordCodecBuilder.<Action.Give>mapCodec(i -> i.group(
                                                                        req("item", Primitives.ID)
                                                                                .forGetter(Action.Give::item),
                                                                        opt("count", Primitives.intRange(1, 6400), 1)
                                                                                .forGetter(Action.Give::count),
                                                                        opt("take", Codec.BOOL, false)
                                                                                .forGetter(Action.Give::take))
                                                                .apply(i, Action.Give::new)))
                                                .add(
                                                        "quest",
                                                        RecordCodecBuilder.<Action.Quest>mapCodec(i -> i.group(
                                                                        req("quest", Primitives.ID)
                                                                                .forGetter(Action.Quest::quest),
                                                                        req("action", Enums.QuestOp.CODEC)
                                                                                .forGetter(Action.Quest::action),
                                                                        opt("objective", Primitives.LOCAL)
                                                                                .forGetter(Action.Quest::objective))
                                                                .apply(i, Action.Quest::new)))
                                                .add(
                                                        "scene",
                                                        RecordCodecBuilder.<Action.PlayScene>mapCodec(
                                                                i -> i.group(req("scene", Primitives.ID)
                                                                                .forGetter(Action.PlayScene::scene))
                                                                        .apply(i, Action.PlayScene::new)))
                                                .add(
                                                        "dialogue",
                                                        RecordCodecBuilder.<Action.OpenDialogue>mapCodec(
                                                                i -> i.group(req("dialogue", Primitives.ID)
                                                                                .forGetter(
                                                                                        Action.OpenDialogue::dialogue))
                                                                        .apply(i, Action.OpenDialogue::new)))
                                                .add(
                                                        "reveal",
                                                        RecordCodecBuilder.<Action.Reveal>mapCodec(
                                                                i -> i.group(req("npc", Primitives.ID)
                                                                                .forGetter(Action.Reveal::npc))
                                                                        .apply(i, Action.Reveal::new)))
                                                .add(
                                                        "together",
                                                        RecordCodecBuilder.<Action.Pair>mapCodec(i -> i.group(
                                                                        opt("npc", Primitives.ID)
                                                                                .forGetter(Action.Pair::npc),
                                                                        req("how", Together.CODEC)
                                                                                .forGetter(Action.Pair::how),
                                                                        opt("item", Primitives.ID)
                                                                                .forGetter(Action.Pair::item),
                                                                        opt("count", Primitives.intRange(1, 6400), 1)
                                                                                .forGetter(Action.Pair::count),
                                                                        opt("free", Codec.BOOL, true)
                                                                                .forGetter(Action.Pair::free))
                                                                .apply(i, Action.Pair::new)))
                                                .add(
                                                        "teleport",
                                                        RecordCodecBuilder.<Action.Teleport>mapCodec(i -> i.group(
                                                                        req("pos", V3.CODEC)
                                                                                .forGetter(Action.Teleport::pos),
                                                                        opt("rot", V3.CODEC)
                                                                                .forGetter(Action.Teleport::rot),
                                                                        opt("anchor", Primitives.ANCHOR)
                                                                                .forGetter(Action.Teleport::anchor))
                                                                .apply(i, Action.Teleport::new)))
                                                .add(
                                                        "message",
                                                        RecordCodecBuilder.<Action.Message>mapCodec(i -> i.group(
                                                                        req("text", Primitives.TEXT_KEY)
                                                                                .forGetter(Action.Message::text))
                                                                .apply(i, Action.Message::new)))))))))))))))))))))))))))))))))
                ))))))).build();
    }
}
