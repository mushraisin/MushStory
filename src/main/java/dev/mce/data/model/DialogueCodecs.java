package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.DialogueNode.*;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Codecs for {@link DialogueNode}: one flat "type" dispatch, field names as in DATA_FORMAT §6. */
public final class DialogueCodecs {
    /** A character, or the player. */
    private static final Codec<ResourceLocation> SPEAKER = Codec.either(
                    Codec.STRING.validate(s -> s.equals(Cue.PLAYER) ? DataResult.success(s) : DataResult.error(() -> "not the player")),
                    Primitives.ID)
            .xmap(e -> e.map(x -> DialogueNode.HERO, id -> id), id ->
                    id.equals(DialogueNode.HERO) ? Either.left(Cue.PLAYER) : Either.right(id));

    private DialogueCodecs() {}

    private static final Codec<String> NODE = Primitives.LOCAL;

    static final Codec<Case> CASE = StrictCodec.of(RecordCodecBuilder.<Case>mapCodec(i -> i.group(
                    req("if", ExprCodec.CODEC).forGetter(Case::when),
                    req("next", NODE).forGetter(Case::next))
            .apply(i, Case::new)));

    static final Codec<Other> OTHER = StrictCodec.of(RecordCodecBuilder.<Other>mapCodec(i -> i.group(
                    req("if", ExprCodec.CODEC).forGetter(Other::when),
                    req("text", Primitives.TEXT_KEY).forGetter(Other::text),
                    opt("mood", Enums.Mood.CODEC).forGetter(Other::mood),
                    opt("anim", Primitives.ID).forGetter(Other::anim),
                    opt("voice", Primitives.ID).forGetter(Other::voice),
                    opt("acts", IndexedListCodec.of(Cue.CODEC, 0, 64), List.<Cue>of())
                            .forGetter(Other::acts))
            .apply(i, Other::new)));

    public static final Codec<DialogueNode> NODE_CODEC = DispatchCodec.<DialogueNode>builder("type", DialogueNode::type)
            .add(
                    "start",
                    RecordCodecBuilder.<Start>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Start::id),
                                    req("next", NODE).forGetter(Start::next))
                            .apply(i, Start::new)))
            .add(
                    "line",
                    RecordCodecBuilder.<Line>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Line::id),
                                    opt("speaker", SPEAKER).forGetter(Line::speaker),
                                    req("text", Primitives.TEXT_KEY).forGetter(Line::text),
                                    opt("portrait", Primitives.LOCAL).forGetter(Line::portrait),
                                    opt("voice", Primitives.ID).forGetter(Line::voice),
                                    opt("ticks", Primitives.TICKS).forGetter(Line::ticks),
                                    opt("introduce", Codec.BOOL, false).forGetter(Line::introduce),
                                    opt("anim", Primitives.ID).forGetter(Line::anim),
                                    opt("mood", Enums.Mood.CODEC).forGetter(Line::mood),
                                    opt("to", Codec.STRING).forGetter(Line::to),
                                    opt("acts", IndexedListCodec.of(Cue.CODEC, 0, 64), List.<Cue>of())
                                            .forGetter(Line::acts),
                                    opt("instead", IndexedListCodec.of(OTHER, 0, 12), List.<Other>of())
                                            .forGetter(Line::instead),
                                    req("next", NODE).forGetter(Line::next))
                            .apply(i, Line::new)))
            .add(
                    "until",
                    RecordCodecBuilder.<Until>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Until::id),
                                    req("when", ExprCodec.CODEC).forGetter(Until::when),
                                    opt("npc", Primitives.ID).forGetter(Until::npc),
                                    opt("says", IndexedListCodec.of(Primitives.TEXT_KEY), List.<String>of())
                                            .forGetter(Until::says),
                                    opt("every", Primitives.doubleRange(1, 3600), 20.0)
                                            .forGetter(Until::every),
                                    opt("timeout", Primitives.TICKS).forGetter(Until::timeout),
                                    opt("timeoutNext", NODE).forGetter(Until::timeoutNext),
                                    req("next", NODE).forGetter(Until::next))
                            .apply(i, Until::new)))
            .add(
                    "act",
                    RecordCodecBuilder.<Mime>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Mime::id),
                                    req("acts", IndexedListCodec.of(Cue.CODEC, 1, 64))
                                            .forGetter(Mime::acts),
                                    req("next", NODE).forGetter(Mime::next))
                            .apply(i, Mime::new)))
            .add(
                    "choice",
                    RecordCodecBuilder.<Choice>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Choice::id),
                                    opt("prompt", Primitives.TEXT_KEY).forGetter(Choice::prompt),
                                    opt("timeout", Primitives.intRange(1, 72000))
                                            .forGetter(Choice::timeout),
                                    opt("timeoutNext", NODE).forGetter(Choice::timeoutNext),
                                    req("options", IndexedListCodec.of(ChoiceOption.CODEC, 1, 6))
                                            .forGetter(Choice::options),
                                    opt("signs", Gesture.Signs.CODEC, Gesture.Signs.HEADS)
                                            .forGetter(Choice::signs),
                                    opt("vote", Vote.CODEC).forGetter(Choice::vote))
                            .apply(i, Choice::new)))
            .add(
                    "branch",
                    RecordCodecBuilder.<Branch>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Branch::id),
                                    req("cases", IndexedListCodec.of(CASE, 1, 64))
                                            .forGetter(Branch::cases),
                                    req("else", NODE).forGetter(Branch::otherwise))
                            .apply(i, Branch::new)))
            .add(
                    "set",
                    RecordCodecBuilder.<SetVar>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(SetVar::id),
                                    req("var", Primitives.ID).forGetter(SetVar::var),
                                    opt("op", Enums.SetOp.CODEC, Enums.SetOp.ASSIGN)
                                            .forGetter(SetVar::op),
                                    req("value", ExprCodec.CODEC).forGetter(SetVar::value),
                                    req("next", NODE).forGetter(SetVar::next))
                            .apply(i, SetVar::new)))
            .add(
                    "give",
                    RecordCodecBuilder.<Give>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Give::id),
                                    req("item", Primitives.ID).forGetter(Give::item),
                                    opt("count", Primitives.intRange(1, 6400), 1)
                                            .forGetter(Give::count),
                                    opt("take", Codec.BOOL, false).forGetter(Give::take),
                                    req("next", NODE).forGetter(Give::next))
                            .apply(i, Give::new)))
            .add(
                    "quest",
                    RecordCodecBuilder.<Quest>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Quest::id),
                                    req("quest", Primitives.ID).forGetter(Quest::quest),
                                    req("action", Enums.QuestOp.CODEC).forGetter(Quest::action),
                                    opt("objective", Primitives.LOCAL).forGetter(Quest::objective),
                                    req("next", NODE).forGetter(Quest::next))
                            .apply(i, Quest::new)))
            .add(
                    "scene",
                    RecordCodecBuilder.<Scene>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Scene::id),
                                    req("scene", Primitives.ID).forGetter(Scene::scene),
                                    opt("wait", Codec.BOOL, true).forGetter(Scene::await),
                                    req("next", NODE).forGetter(Scene::next))
                            .apply(i, Scene::new)))
            .add(
                    "lead",
                    RecordCodecBuilder.<Lead>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Lead::id),
                                    req("npc", Primitives.ID).forGetter(Lead::npc),
                                    req("path", IndexedListCodec.of(V3.CODEC, 1, 64))
                                            .forGetter(Lead::path),
                                    opt("anchor", Primitives.ANCHOR).forGetter(Lead::anchor),
                                    opt("speed", Primitives.doubleRange(0.1, 3), 1.0)
                                            .forGetter(Lead::speed),
                                    opt("distance", Primitives.doubleRange(2, 32), 6.0)
                                            .forGetter(Lead::distance),
                                    opt("wait", Codec.BOOL, false).forGetter(Lead::await),
                                    req("next", NODE).forGetter(Lead::next))
                            .apply(i, Lead::new)))
            .add(
                    "teleport",
                    RecordCodecBuilder.<Teleport>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Teleport::id),
                                    req("pos", V3.CODEC).forGetter(Teleport::pos),
                                    opt("rot", V3.CODEC).forGetter(Teleport::rot),
                                    opt("anchor", Primitives.ANCHOR).forGetter(Teleport::anchor),
                                    req("next", NODE).forGetter(Teleport::next))
                            .apply(i, Teleport::new)))
            .add(
                    "wait",
                    RecordCodecBuilder.<Wait>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Wait::id),
                                    req("ticks", Primitives.intRange(1, 72000)).forGetter(Wait::ticks),
                                    req("next", NODE).forGetter(Wait::next))
                            .apply(i, Wait::new)))
            .add(
                    "camera",
                    RecordCodecBuilder.<Camera>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Camera::id),
                                    req("view", Enums.TalkView.CODEC).forGetter(Camera::view),
                                    opt("npc", Primitives.ID).forGetter(Camera::npc),
                                    opt("blend", Primitives.TICKS, 0).forGetter(Camera::blend),
                                    req("next", NODE).forGetter(Camera::next))
                            .apply(i, Camera::new)))
            .add(
                    "sound",
                    RecordCodecBuilder.<Sound>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Sound::id),
                                    req("sound", Primitives.ID).forGetter(Sound::sound),
                                    opt("category", Enums.AudioCategory.CODEC, Enums.AudioCategory.SFX)
                                            .forGetter(Sound::category),
                                    opt("volume", Primitives.floatRange(0f, 4f), 1f)
                                            .forGetter(Sound::volume),
                                    req("next", NODE).forGetter(Sound::next))
                            .apply(i, Sound::new)))
            .add(
                    "animation",
                    RecordCodecBuilder.<Animation>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Animation::id),
                                    req("target", Target.CODEC).forGetter(Animation::target),
                                    req("anim", Primitives.ID).forGetter(Animation::anim),
                                    opt("wait", Codec.BOOL, false).forGetter(Animation::await),
                                    req("next", NODE).forGetter(Animation::next))
                            .apply(i, Animation::new)))
            .add(
                    "spawn",
                    RecordCodecBuilder.<Spawn>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Spawn::id),
                                    req("npc", Primitives.ID).forGetter(Spawn::npc),
                                    req("actor", Primitives.LOCAL).forGetter(Spawn::actor),
                                    req("pos", V3.CODEC).forGetter(Spawn::pos),
                                    req("next", NODE).forGetter(Spawn::next))
                            .apply(i, Spawn::new)))
            .add(
                    "despawn",
                    RecordCodecBuilder.<Despawn>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Despawn::id),
                                    req("actor", Primitives.LOCAL).forGetter(Despawn::actor),
                                    req("next", NODE).forGetter(Despawn::next))
                            .apply(i, Despawn::new)))
            .add(
                    "reveal",
                    RecordCodecBuilder.<Reveal>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Reveal::id),
                                    req("npc", Primitives.ID).forGetter(Reveal::npc),
                                    req("next", NODE).forGetter(Reveal::next))
                            .apply(i, Reveal::new)))
            .add(
                    "checkpoint",
                    RecordCodecBuilder.<Checkpoint>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Checkpoint::id),
                                    req("name", Primitives.LOCAL).forGetter(Checkpoint::name),
                                    req("next", NODE).forGetter(Checkpoint::next))
                            .apply(i, Checkpoint::new)))
            .add(
                    "do",
                    RecordCodecBuilder.<Do>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(Do::id),
                                    req("do", IndexedListCodec.of(Action.CODEC, 1, 64))
                                            .forGetter(Do::actions),
                                    opt("wait", Codec.BOOL, false).forGetter(Do::await),
                                    req("next", NODE).forGetter(Do::next))
                            .apply(i, Do::new)))
            .add(
                    "end",
                    RecordCodecBuilder.<End>mapCodec(i -> i.group(
                                    req("id", NODE).forGetter(End::id),
                                    opt("ending", Primitives.ID).forGetter(End::ending))
                            .apply(i, End::new)))
            .build();
}
