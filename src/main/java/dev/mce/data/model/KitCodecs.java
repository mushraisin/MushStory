package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Codecs of the actions that show or change something in the game: {@link Action.Kit} (D42). */
final class KitCodecs {
    private KitCodecs() {}

    /** Actions inside an action; looked up late, because this list is a part of the codec it uses. */
    static final Codec<List<Action>> NESTED = Codec.lazyInitialized(() -> IndexedListCodec.of(Action.CODEC, 0, 64));

    private static final Codec<Action.Chance> CHANCE = RecordCodecBuilder.create(i -> i.group(
                    opt("chance", Primitives.intRange(1, 100), 1).forGetter(Action.Chance::chance),
                    opt("do", NESTED, List.<Action>of()).forGetter(Action.Chance::actions))
            .apply(i, Action.Chance::new));

    private static final Codec<Action.Examine.Detail> DETAIL = RecordCodecBuilder.create(i -> i.group(
                    req("side", Enums.ItemSide.CODEC).forGetter(Action.Examine.Detail::side),
                    opt("text", Primitives.TEXT_KEY).forGetter(Action.Examine.Detail::text),
                    opt("do", NESTED, List.<Action>of()).forGetter(Action.Examine.Detail::actions))
            .apply(i, Action.Examine.Detail::new));

    private static final Codec<Action.Ware> WARE = RecordCodecBuilder.create(i -> i.group(
                    req("item", Primitives.ID).forGetter(Action.Ware::item),
                    opt("count", Primitives.intRange(1, 6400), 1).forGetter(Action.Ware::count),
                    opt("pay", Primitives.ID, Money.ITEM)
                            .forGetter(Action.Ware::pay),
                    opt("price", Primitives.intRange(0, 6400), 1).forGetter(Action.Ware::price),
                    opt("limit", Primitives.intRange(1, 1000)).forGetter(Action.Ware::limit),
                    opt("require", ExprCodec.CODEC).forGetter(Action.Ware::require),
                    opt("do", NESTED, List.<Action>of()).forGetter(Action.Ware::actions))
            .apply(i, Action.Ware::new));

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "note",
                        RecordCodecBuilder.<Action.Note>mapCodec(i -> i.group(
                                        req("note", Primitives.ID).forGetter(Action.Note::note),
                                        opt("open", Codec.BOOL, true).forGetter(Action.Note::open))
                                .apply(i, Action.Note::new)))
                .add(
                        "title",
                        RecordCodecBuilder.<Action.Title>mapCodec(i -> i.group(
                                        req("text", Primitives.TEXT_KEY).forGetter(Action.Title::text),
                                        opt("sub", Primitives.TEXT_KEY).forGetter(Action.Title::sub),
                                        opt("ticks", Primitives.intRange(20, 1200), 90)
                                                .forGetter(Action.Title::ticks),
                                        opt("look", TitleLook.CODEC).forGetter(Action.Title::look))
                                .apply(i, Action.Title::new)))
                .add(
                        "screen_text",
                        RecordCodecBuilder.<Action.Words>mapCodec(i -> i.group(
                                        req("text", Primitives.TEXT_KEY).forGetter(Action.Words::text),
                                        opt("ticks", Primitives.intRange(1, 72000), 80).forGetter(Action.Words::ticks),
                                        ScreenText.MAP.forGetter(Action.Words::look))
                                .apply(i, Action.Words::new)))
                .add(
                        "code",
                        RecordCodecBuilder.<Action.Code>mapCodec(i -> i.group(
                                        req("text", Primitives.TEXT_KEY).forGetter(Action.Code::text),
                                        req("answer", Codec.STRING).forGetter(Action.Code::answer),
                                        opt("tries", Primitives.intRange(0, 100), 0)
                                                .forGetter(Action.Code::tries),
                                        opt("look", Enums.LockLook.CODEC).forGetter(Action.Code::look),
                                        opt("right", NESTED, List.<Action>of()).forGetter(Action.Code::right),
                                        opt("wrong", NESTED, List.<Action>of()).forGetter(Action.Code::wrong))
                                .apply(i, Action.Code::new)))
                .add(
                        "door",
                        RecordCodecBuilder.<Action.Door>mapCodec(i -> i.group(
                                        req("pos", V3.CODEC).forGetter(Action.Door::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Action.Door::anchor),
                                        opt("open", Codec.BOOL, true).forGetter(Action.Door::open))
                                .apply(i, Action.Door::new)))
                .add(
                        "block",
                        RecordCodecBuilder.<Action.Block>mapCodec(i -> i.group(
                                        req("pos", V3.CODEC).forGetter(Action.Block::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Action.Block::anchor),
                                        req("block", Codec.STRING).forGetter(Action.Block::block))
                                .apply(i, Action.Block::new)))
                .add(
                        "sound",
                        RecordCodecBuilder.<Action.Sound>mapCodec(i -> i.group(
                                        req("sound", Primitives.ID).forGetter(Action.Sound::sound),
                                        opt("volume", Primitives.floatRange(0f, 4f), 1f)
                                                .forGetter(Action.Sound::volume),
                                        opt("pitch", Primitives.floatRange(0.5f, 2f), 1f)
                                                .forGetter(Action.Sound::pitch))
                                .apply(i, Action.Sound::new)))
                .add(
                        "examine",
                        RecordCodecBuilder.<Action.Examine>mapCodec(i -> i.group(
                                        req("item", Primitives.ID).forGetter(Action.Examine::item),
                                        opt("text", Primitives.TEXT_KEY).forGetter(Action.Examine::text),
                                        opt("side", Enums.ItemSide.CODEC).forGetter(Action.Examine::side),
                                        opt("secret", Primitives.TEXT_KEY).forGetter(Action.Examine::secret),
                                        opt("found", NESTED, List.<Action>of()).forGetter(Action.Examine::found),
                                        opt("details", DETAIL.listOf(1, 6), List.<Action.Examine.Detail>of())
                                                .forGetter(Action.Examine::details))
                                .apply(i, Action.Examine::new)))
                .add(
                        "later",
                        RecordCodecBuilder.<Action.Later>mapCodec(i -> i.group(
                                        opt("ticks", Primitives.intRange(1, 72000), 1)
                                                .forGetter(Action.Later::ticks),
                                        opt("until", ExprCodec.CODEC).forGetter(Action.Later::until),
                                        req("do", NESTED).forGetter(Action.Later::actions))
                                .apply(i, Action.Later::new)))
                .add(
                        "move",
                        RecordCodecBuilder.<Action.Move>mapCodec(i -> i.group(
                                        opt("gait", Primitives.ID).forGetter(Action.Move::gait),
                                        opt("idle", Primitives.ID).forGetter(Action.Move::idle),
                                        opt("speed", Codec.doubleRange(0.05, 3), 1.0)
                                                .forGetter(Action.Move::speed),
                                        opt("perspective", Enums.Perspective.CODEC)
                                                .forGetter(Action.Move::perspective),
                                        opt("blend", Primitives.TICKS, 40).forGetter(Action.Move::blend),
                                        opt("run", Codec.BOOL, false).forGetter(Action.Move::run),
                                        opt("jump", Codec.BOOL, false).forGetter(Action.Move::jump),
                                        opt("pos", V3.CODEC).forGetter(Action.Move::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Action.Move::anchor),
                                        opt("radius", Codec.doubleRange(0.5, 64), 2.0)
                                                .forGetter(Action.Move::radius),
                                        opt("text", Primitives.TEXT_KEY).forGetter(Action.Move::text),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Action.Move::then))
                                .apply(
                                        i,
                                        (gait, idle, speed, view, blend, run, jump, pos, anchor, radius, text, then) ->
                                                new Action.Move(
                                                        gait,
                                                        idle,
                                                        speed,
                                                        view,
                                                        blend,
                                                        run,
                                                        jump,
                                                        pos.map(p -> new Action.To(p, anchor, radius)),
                                                        text,
                                                        then))))
                .add(
                        "move_free",
                        RecordCodecBuilder.<Action.MoveFree>mapCodec(
                                i -> i.group(opt("blend", Primitives.TICKS, 30).forGetter(Action.MoveFree::blend))
                                        .apply(i, Action.MoveFree::new)))
                .add(
                        "heart",
                        RecordCodecBuilder.<Action.Heart>mapCodec(i -> i.group(
                                        opt("rate", Primitives.intRange(30, 200), 80)
                                                .forGetter(Action.Heart::rate),
                                        opt("power", Primitives.floatRange(0f, 1f), 0.6f)
                                                .forGetter(Action.Heart::power),
                                        opt("ticks", Primitives.TICKS, 0).forGetter(Action.Heart::ticks),
                                        opt("sound", Codec.BOOL, true).forGetter(Action.Heart::sound),
                                        opt("faint", Codec.BOOL, false).forGetter(Action.Heart::faint))
                                .apply(i, Action.Heart::new)))
                .add(
                        "step_done",
                        RecordCodecBuilder.<StepDone>mapCodec(i -> i.group(
                                        req("step", Codec.STRING).forGetter(StepDone::step),
                                        opt("lost", Codec.BOOL, false).forGetter(StepDone::lost))
                                .apply(i, StepDone::new)))
                .add(
                        "heart_stop",
                        RecordCodecBuilder.<Action.HeartStop>mapCodec(
                                i -> i.group(opt("blend", Primitives.TICKS, 60).forGetter(Action.HeartStop::blend))
                                        .apply(i, Action.HeartStop::new)))
                .add(
                        "random",
                        RecordCodecBuilder.<Action.Random>mapCodec(i -> i.group(
                                        req("chances", IndexedListCodec.of(CHANCE, 1, 32))
                                                .forGetter(Action.Random::chances))
                                .apply(i, Action.Random::new)))
                .add(
                        "timer",
                        RecordCodecBuilder.<Action.Timer>mapCodec(i -> i.group(
                                        opt("name", Primitives.LOCAL, "timer").forGetter(Action.Timer::name),
                                        req("ticks", Primitives.intRange(20, 72000))
                                                .forGetter(Action.Timer::ticks),
                                        opt("text", Primitives.TEXT_KEY).forGetter(Action.Timer::text),
                                        opt("do", NESTED, List.<Action>of()).forGetter(Action.Timer::actions))
                                .apply(i, Action.Timer::new)))
                .add(
                        "timer_stop",
                        RecordCodecBuilder.<Action.TimerStop>mapCodec(i -> i.group(
                                        opt("name", Primitives.LOCAL, "timer").forGetter(Action.TimerStop::name))
                                .apply(i, Action.TimerStop::new)))
                .add(
                        "shop",
                        RecordCodecBuilder.<Action.Shop>mapCodec(i -> i.group(
                                        req("text", Primitives.TEXT_KEY).forGetter(Action.Shop::text),
                                        opt("look", Places.ShopLook.CODEC, Places.ShopLook.WAGON)
                                                .forGetter(Action.Shop::look),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Action.Shop::anchor),
                                        opt("npc", Primitives.ID).forGetter(Action.Shop::npc),
                                        opt("friends", Primitives.intRange(0, 90), 0)
                                                .forGetter(Action.Shop::friends),
                                        req("goods", IndexedListCodec.of(WARE, 1, 64))
                                                .forGetter(Action.Shop::goods))
                                .apply(i, Action.Shop::new)))
                .add(
                        "check",
                        RecordCodecBuilder.<Action.Check>mapCodec(i -> i.group(
                                        req("if", ExprCodec.CODEC).forGetter(Action.Check::condition),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Action.Check::then),
                                        opt("else", NESTED, List.<Action>of()).forGetter(Action.Check::otherwise))
                                .apply(i, Action.Check::new)))
                .add(
                        "once",
                        RecordCodecBuilder.<Action.Once>mapCodec(i -> i.group(
                                        opt("often", Often.CODEC, Often.ONCE).forGetter(Action.Once::often),
                                        opt("do", NESTED, List.<Action>of()).forGetter(Action.Once::actions),
                                        opt("else", NESTED, List.<Action>of()).forGetter(Action.Once::otherwise))
                                .apply(i, Action.Once::new)))
                .add(
                        "act",
                        RecordCodecBuilder.<Action.Act>mapCodec(i -> i.group(
                                        opt("npc", Primitives.ID).forGetter(Action.Act::npc),
                                        opt("anim", Primitives.ID).forGetter(Action.Act::anim),
                                        opt("loop", Codec.BOOL, false).forGetter(Action.Act::loop))
                                .apply(i, Action.Act::new)))
                .add(
                        "walk",
                        RecordCodecBuilder.<Action.Walk>mapCodec(i -> i.group(
                                        req("npc", Primitives.ID).forGetter(Action.Walk::npc),
                                        req("pos", V3.CODEC).forGetter(Action.Walk::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Action.Walk::anchor),
                                        opt("speed", Codec.doubleRange(0.1, 3), 1.0)
                                                .forGetter(Action.Walk::speed),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Action.Walk::then))
                                .apply(i, Action.Walk::new)))
                .add(
                        "music",
                        RecordCodecBuilder.<Action.Music>mapCodec(i -> i.group(
                                        opt("sound", Primitives.ID).forGetter(Action.Music::sound),
                                        opt("volume", Primitives.floatRange(0f, 1f), 1f)
                                                .forGetter(Action.Music::volume),
                                        opt("fade", Primitives.TICKS, 40).forGetter(Action.Music::fade))
                                .apply(i, Action.Music::new)))
                .add(
                        "chapter",
                        RecordCodecBuilder.<Action.Chapter>mapCodec(
                                i -> i.group(req("chapter", Primitives.ID).forGetter(Action.Chapter::chapter))
                                        .apply(i, Action.Chapter::new)))
                .add(
                        "ending",
                        RecordCodecBuilder.<Action.Ending>mapCodec(
                                i -> i.group(req("ending", Primitives.ID).forGetter(Action.Ending::ending))
                                        .apply(i, Action.Ending::new)))
                .add(
                        "filter",
                        RecordCodecBuilder.<Action.Filter>mapCodec(i -> i.group(
                                        opt("look", Enums.Look.CODEC).forGetter(Action.Filter::look),
                                        opt("power", Primitives.floatRange(0f, 1f), 1f)
                                                .forGetter(Action.Filter::power),
                                        opt("color", Primitives.COLOR_RGB).forGetter(Action.Filter::color),
                                        opt("blend", Primitives.intRange(0, 1200), 20)
                                                .forGetter(Action.Filter::blend),
                                        opt("ticks", Primitives.intRange(1, 72000))
                                                .forGetter(Action.Filter::ticks))
                                .apply(i, Action.Filter::new)))
                .add(
                        "effect",
                        RecordCodecBuilder.<Action.Effect>mapCodec(i -> i.group(
                                        req("effect", Primitives.ID).forGetter(Action.Effect::effect),
                                        opt("npc", Primitives.ID).forGetter(Action.Effect::npc),
                                        opt("at", Contact.CODEC).forGetter(Action.Effect::at),
                                        opt("pos", V3.CODEC).forGetter(Action.Effect::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Action.Effect::anchor),
                                        opt("ticks", Primitives.intRange(1, 72000))
                                                .forGetter(Action.Effect::ticks),
                                        opt("scale", Primitives.doubleRange(0.05, 20), 1.0)
                                                .forGetter(Action.Effect::scale))
                                .apply(i, Action.Effect::new)))
                .add(
                        "function",
                        RecordCodecBuilder.<Action.Function>mapCodec(
                                i -> i.group(req("function", Primitives.ID).forGetter(Action.Function::function))
                                        .apply(i, Action.Function::new)));
    }
}
