package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.TrackKey.Blur;
import dev.mce.data.model.TrackKey.Effect;
import dev.mce.data.model.TrackKey.Event;
import dev.mce.data.model.TrackKey.Filter;
import dev.mce.data.model.TrackKey.Jump;
import dev.mce.data.model.TrackKey.Look;
import dev.mce.data.model.TrackKey.Speed;

/** Event keys about control, time and the look of the picture (DATA_FORMAT §7.6, §7.7). */
final class SceneEventCodecs {
    private SceneEventCodecs() {}

    private static final MapCodec<Integer> T = req("t", Primitives.TICKS);

    static DispatchCodec.Builder<Event> add(DispatchCodec.Builder<Event> b) {
        return b.add(
                        "control",
                        RecordCodecBuilder.<TrackKey.Control>mapCodec(i -> i.group(
                                        T.forGetter(TrackKey.Control::t),
                                        opt("mode", Control.Mode.CODEC, Control.Mode.CHOOSE)
                                                .forGetter(TrackKey.Control::mode),
                                        opt("ticks", Primitives.TICKS, 0).forGetter(TrackKey.Control::ticks),
                                        req("keys", IndexedListCodec.of(Control.Input.CODEC))
                                                .forGetter(TrackKey.Control::inputs),
                                        opt("text", Primitives.TEXT_KEY).forGetter(TrackKey.Control::text),
                                        opt("time", Primitives.TICKS, 0).forGetter(TrackKey.Control::time),
                                        opt("speed", Primitives.floatRange(0f, 4f))
                                                .forGetter(TrackKey.Control::speed),
                                        opt("presses", Primitives.intRange(1, 200), 8)
                                                .forGetter(TrackKey.Control::presses),
                                        opt("slip", Primitives.floatRange(0f, 4f), 0f)
                                                .forGetter(TrackKey.Control::slip),
                                        opt("then", Control.Outcome.CODEC, Control.Outcome.NONE)
                                                .forGetter(TrackKey.Control::then),
                                        opt("else", Control.Outcome.CODEC, Control.Outcome.NONE)
                                                .forGetter(TrackKey.Control::miss),
                                        opt("cursor", com.mojang.serialization.Codec.BOOL, false)
                                                .forGetter(TrackKey.Control::cursor),
                                        opt("vote", Vote.CODEC).forGetter(TrackKey.Control::vote))
                                .apply(i, TrackKey.Control::new)))
                .add(
                        "do",
                        RecordCodecBuilder.<TrackKey.Do>mapCodec(i -> i.group(
                                        T.forGetter(TrackKey.Do::t),
                                        req("do", IndexedListCodec.of(Action.CODEC, 1, 64))
                                                .forGetter(TrackKey.Do::actions))
                                .apply(i, TrackKey.Do::new)))
                .add(
                        "look",
                        RecordCodecBuilder.<Look>mapCodec(i -> i.group(
                                        T.forGetter(Look::t),
                                        req("ticks", Primitives.intRange(1, 72000))
                                                .forGetter(Look::ticks),
                                        opt("yaw", Primitives.floatRange(0f, 180f), 60f)
                                                .forGetter(Look::yaw),
                                        opt("pitch", Primitives.floatRange(0f, 90f), 35f)
                                                .forGetter(Look::pitch))
                                .apply(i, Look::new)))
                .add(
                        "jump",
                        RecordCodecBuilder.<Jump>mapCodec(i -> i.group(
                                        T.forGetter(Jump::t),
                                        req("to", Primitives.LOCAL).forGetter(Jump::to),
                                        opt("when", ExprCodec.CODEC).forGetter(Jump::when))
                                .apply(i, Jump::new)))
                .add(
                        "speed",
                        RecordCodecBuilder.<Speed>mapCodec(i -> i.group(
                                        T.forGetter(Speed::t),
                                        req("speed", Primitives.floatRange(0.05f, 4f))
                                                .forGetter(Speed::speed),
                                        req("ticks", Primitives.intRange(1, 72000))
                                                .forGetter(Speed::ticks),
                                        opt("blend", Primitives.intRange(0, 200), 4)
                                                .forGetter(Speed::blend))
                                .apply(i, Speed::new)))
                .add(
                        "filter",
                        RecordCodecBuilder.<Filter>mapCodec(i -> i.group(
                                        T.forGetter(Filter::t),
                                        req("look", Enums.Look.CODEC).forGetter(Filter::look),
                                        req("ticks", Primitives.intRange(1, 72000))
                                                .forGetter(Filter::ticks),
                                        opt("power", Primitives.floatRange(0f, 1f), 1f)
                                                .forGetter(Filter::power),
                                        opt("to", Primitives.floatRange(0f, 1f)).forGetter(Filter::to),
                                        opt("color", Primitives.COLOR_RGB).forGetter(Filter::color),
                                        opt("blend", Primitives.intRange(0, 200), 10)
                                                .forGetter(Filter::blend))
                                .apply(i, Filter::new)))
                .add(
                        "effect",
                        RecordCodecBuilder.<Effect>mapCodec(i -> i.group(
                                        T.forGetter(Effect::t),
                                        req("effect", Primitives.ID).forGetter(Effect::effect),
                                        opt("ticks", Primitives.intRange(1, 72000))
                                                .forGetter(Effect::ticks),
                                        opt("on", Primitives.LOCAL).forGetter(Effect::on),
                                        opt("at", Contact.CODEC).forGetter(Effect::at),
                                        opt("pos", V3.CODEC, V3.ZERO).forGetter(Effect::pos),
                                        opt("scale", Primitives.doubleRange(0.05, 20), 1.0)
                                                .forGetter(Effect::scale),
                                        opt("turn", Primitives.doubleRange(-360, 360), 0.0)
                                                .forGetter(Effect::turn))
                                .apply(i, Effect::new)))
                .add(
                        "blur",
                        RecordCodecBuilder.<Blur>mapCodec(i -> i.group(
                                        T.forGetter(Blur::t),
                                        req("ticks", Primitives.intRange(1, 72000))
                                                .forGetter(Blur::ticks),
                                        opt("on", Target.CODEC).forGetter(Blur::on),
                                        opt("power", Primitives.floatRange(0f, 1f), 0.6f)
                                                .forGetter(Blur::power),
                                        opt("blend", Primitives.intRange(0, 200), 10)
                                                .forGetter(Blur::blend))
                                .apply(i, Blur::new)));
    }
}
