package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.TrackKey.*;
import java.util.List;

/** Key codecs per track type (DATA_FORMAT §7.2). */
public final class TrackKeyCodecs {
    private TrackKeyCodecs() {}

    private static final MapCodec<Integer> T = req("t", Primitives.TICKS);

    public static final Codec<TrackKey> CAMERA = StrictCodec.of(RecordCodecBuilder.<Camera>mapCodec(
                    i -> i.group(T.forGetter(Camera::t), CameraShot.MAP.forGetter(Camera::shot))
                            .apply(i, Camera::new)))
            .<TrackKey>xmap(k -> k, k -> (Camera) k);

    public static final Codec<TrackKey> ACTOR = StrictCodec.of(RecordCodecBuilder.<Actor>mapCodec(i -> i.group(
                            T.forGetter(Actor::t),
                            req("pos", V3.CODEC).forGetter(Actor::pos),
                            opt("rot", V3.CODEC).forGetter(Actor::rot),
                            opt("ease", Easing.CODEC, Easing.EASE_IN_OUT).forGetter(Actor::ease),
                            opt("lookAt", Target.CODEC).forGetter(Actor::lookAt),
                            opt("smooth", Codec.BOOL, false).forGetter(Actor::smooth),
                            opt("gait", Primitives.ID).forGetter(Actor::gait),
                            opt("with", Primitives.LOCAL).forGetter(Actor::with))
                    .apply(i, Actor::new)))
            .<TrackKey>xmap(k -> k, k -> (Actor) k);

    private static final V3 ONE = new V3(1, 1, 1);

    /** One number for all sides, or three: along forward, up, right. */
    private static final Codec<V3> SCALE = Codec.either(Codec.DOUBLE, V3.CODEC)
            .xmap(
                    e -> e.map(d -> new V3(d, d, d), v -> v),
                    v -> v.x() == v.y() && v.y() == v.z() ? Either.left(v.x()) : Either.right(v));

    public static final Codec<TrackKey> PROP = StrictCodec.of(RecordCodecBuilder.<TrackKey.Prop>mapCodec(i -> i.group(
                            T.forGetter(TrackKey.Prop::t),
                            opt("pos", V3.CODEC, V3.ZERO).forGetter(TrackKey.Prop::pos),
                            opt("rot", V3.CODEC, V3.ZERO).forGetter(TrackKey.Prop::rot),
                            opt("scale", SCALE, ONE).forGetter(TrackKey.Prop::scale),
                            opt("ease", Easing.CODEC, Easing.EASE_IN_OUT).forGetter(TrackKey.Prop::ease),
                            opt("smooth", Codec.BOOL, false).forGetter(TrackKey.Prop::smooth),
                            opt("on", Primitives.LOCAL).forGetter(TrackKey.Prop::on),
                            opt("at", Contact.CODEC).forGetter(TrackKey.Prop::at),
                            opt("block", V3.CODEC).forGetter(TrackKey.Prop::block),
                            opt("hidden", Codec.BOOL, false).forGetter(TrackKey.Prop::hidden),
                            opt("power", Primitives.doubleRange(0, Lamp.MOST_POWER))
                                    .forGetter(TrackKey.Prop::power),
                            opt("color", Primitives.COLOR_RGB).forGetter(TrackKey.Prop::color),
                            opt("apart", Primitives.doubleRange(0, 1), 0.0).forGetter(TrackKey.Prop::apart))
                    .apply(i, TrackKey.Prop::new)))
            .<TrackKey>xmap(k -> k, k -> (TrackKey.Prop) k);

    private static final Codec<Double> PART = Primitives.doubleRange(0, 1);

    public static final Codec<TrackKey> SKY = StrictCodec.of(RecordCodecBuilder.<Sky>mapCodec(i -> i.group(
                            T.forGetter(Sky::t),
                            opt("look", SkyLook.CODEC, SkyLook.USUAL).forGetter(Sky::look),
                            opt("low", Primitives.COLOR_RGB).forGetter(Sky::low),
                            opt("middle", Primitives.COLOR_RGB).forGetter(Sky::middle),
                            opt("high", Primitives.COLOR_RGB).forGetter(Sky::high),
                            opt("glow", Primitives.COLOR_RGB).forGetter(Sky::glow),
                            opt("light", Primitives.COLOR_RGB).forGetter(Sky::light),
                            opt("turn", Codec.DOUBLE).forGetter(Sky::turn),
                            opt("haze", Primitives.doubleRange(4, 2000)).forGetter(Sky::haze),
                            opt("clouds", PART).forGetter(Sky::clouds),
                            opt("stars", PART).forGetter(Sky::stars),
                            opt("ease", Easing.CODEC, Easing.EASE_IN_OUT).forGetter(Sky::ease))
                    .apply(i, Sky::new)))
            .<TrackKey>xmap(k -> k, k -> (Sky) k);

    public static final Codec<TrackKey> PLANET = StrictCodec.of(RecordCodecBuilder.<Planet>mapCodec(i -> i.group(
                            T.forGetter(Planet::t),
                            opt("near", PART, 0.3).forGetter(Planet::near),
                            opt("turn", Codec.DOUBLE, 0.0).forGetter(Planet::turn),
                            opt("up", Codec.DOUBLE, 30.0).forGetter(Planet::up),
                            opt("spin", Codec.DOUBLE, 0.0).forGetter(Planet::spin),
                            opt("tilt", Codec.DOUBLE, 0.0).forGetter(Planet::tilt),
                            opt("sun", Codec.DOUBLE, 60.0).forGetter(Planet::sun),
                            opt("crack", PART, 0.0).forGetter(Planet::crack),
                            opt("mist", PART, 0.3).forGetter(Planet::mist),
                            opt("tone", PART, 0.75).forGetter(Planet::tone),
                            opt("lights", Primitives.doubleRange(0, 3), 1.0).forGetter(Planet::lights),
                            opt("air", Primitives.COLOR_RGB).forGetter(Planet::air),
                            opt("land", Codec.STRING).forGetter(Planet::land),
                            opt("size", Primitives.intRange(48, 1200)).forGetter(Planet::size),
                            opt("hidden", Codec.BOOL, false).forGetter(Planet::hidden),
                            opt("ease", Easing.CODEC).forGetter(Planet::ease))
                    .apply(i, Planet::new)))
            .<TrackKey>xmap(k -> k, k -> (Planet) k);

    public static final Codec<TrackKey> ANIM = StrictCodec.of(RecordCodecBuilder.<Anim>mapCodec(i -> i.group(
                            T.forGetter(Anim::t),
                            req("anim", Primitives.ID).forGetter(Anim::anim),
                            opt("loop", Codec.BOOL, false).forGetter(Anim::loop),
                            opt("speed", Primitives.floatRange(0.05f, 20f), 1f).forGetter(Anim::speed),
                            opt("part", AnimDef.Part.CODEC, AnimDef.Part.ALL).forGetter(Anim::part),
                            opt("mirror", Codec.BOOL, false).forGetter(Anim::mirror),
                            opt("from", Primitives.TICKS, 0).forGetter(Anim::from),
                            opt("blend", Primitives.intRange(0, 100)).forGetter(Anim::blend))
                    .apply(i, Anim::new)))
            .<TrackKey>xmap(k -> k, k -> (Anim) k);

    public static final Codec<TrackKey> POSE = StrictCodec.of(RecordCodecBuilder.<TrackKey.Pose>mapCodec(i -> i.group(
                            T.forGetter(TrackKey.Pose::t),
                            opt("ease", Easing.CODEC, Easing.EASE_IN_OUT).forGetter(TrackKey.Pose::ease),
                            AnimDef.Key.ROT.forGetter(TrackKey.Pose::rot),
                            AnimDef.Key.POS.forGetter(TrackKey.Pose::pos),
                            AnimDef.Key.FACE.forGetter(TrackKey.Pose::face),
                            AnimDef.Key.FACE_POS.forGetter(TrackKey.Pose::facePos),
                            AnimDef.Key.FACE_SIZE.forGetter(TrackKey.Pose::faceSize),
                            opt("free", Codec.BOOL, false).forGetter(TrackKey.Pose::free))
                    .apply(i, TrackKey.Pose::new)))
            .<TrackKey>xmap(k -> k, k -> (TrackKey.Pose) k);

    private static final Codec<TrackKey.Level> LEVEL =
            StrictCodec.of(RecordCodecBuilder.<TrackKey.Level>mapCodec(i -> i.group(
                            req("t", Primitives.TICKS).forGetter(TrackKey.Level::t),
                            req("volume", Primitives.floatRange(0f, 4f)).forGetter(TrackKey.Level::volume))
                    .apply(i, TrackKey.Level::new)));

    public static final Codec<TrackKey> AUDIO = StrictCodec.of(RecordCodecBuilder.<Audio>mapCodec(i -> i.group(
                            T.forGetter(Audio::t),
                            req("sound", Primitives.ID).forGetter(Audio::sound),
                            opt("category", Enums.AudioCategory.CODEC, Enums.AudioCategory.SFX)
                                    .forGetter(Audio::category),
                            opt("volume", Primitives.floatRange(0f, 4f), 1f).forGetter(Audio::volume),
                            opt("pitch", Primitives.floatRange(0.5f, 2f), 1f).forGetter(Audio::pitch),
                            opt("fadeIn", Primitives.TICKS, 0).forGetter(Audio::fadeIn),
                            opt("fadeOut", Primitives.TICKS, 0).forGetter(Audio::fadeOut),
                            opt("pos", V3.CODEC).forGetter(Audio::pos),
                            opt("duck", Primitives.floatRange(0f, 1f)).forGetter(Audio::duck),
                            opt("from", Primitives.TICKS, 0).forGetter(Audio::from),
                            opt("ticks", Primitives.TICKS).forGetter(Audio::ticks),
                            opt("levels", LEVEL.listOf(), List.of()).forGetter(Audio::levels))
                    .apply(i, Audio::new)))
            .<TrackKey>xmap(k -> k, k -> (Audio) k);

    public static final Codec<TrackKey> SUBTITLE = StrictCodec.of(RecordCodecBuilder.<Subtitle>mapCodec(i -> i.group(
                            T.forGetter(Subtitle::t),
                            req("text", Primitives.TEXT_KEY).forGetter(Subtitle::text),
                            opt("speaker", Primitives.ID).forGetter(Subtitle::speaker),
                            req("ticks", Primitives.intRange(1, 72000)).forGetter(Subtitle::ticks),
                            opt("mood", Enums.Mood.CODEC).forGetter(Subtitle::mood))
                    .apply(i, Subtitle::new)))
            .<TrackKey>xmap(k -> k, k -> (Subtitle) k);

    public static final Codec<TrackKey> TEXT = StrictCodec.of(RecordCodecBuilder.<TrackKey.Text>mapCodec(i -> i.group(
                            T.forGetter(TrackKey.Text::t),
                            req("text", Primitives.TEXT_KEY).forGetter(TrackKey.Text::text),
                            req("ticks", Primitives.intRange(1, 72000)).forGetter(TrackKey.Text::ticks),
                            ScreenText.MAP.forGetter(TrackKey.Text::look))
                    .apply(i, TrackKey.Text::new)))
            .<TrackKey>xmap(k -> k, k -> (TrackKey.Text) k);

    private static final Codec<Event> EVENT_DISPATCH = SceneEventCodecs.add(
                    DispatchCodec.<Event>builder("action", Event::action))
            .add(
                    "shake",
                    RecordCodecBuilder.<Shake>mapCodec(i -> i.group(
                                    T.forGetter(Shake::t),
                                    req("power", Primitives.floatRange(0f, 1f)).forGetter(Shake::power),
                                    req("ticks", Primitives.intRange(1, 1200)).forGetter(Shake::ticks))
                            .apply(i, Shake::new)))
            .add(
                    "fade",
                    RecordCodecBuilder.<Fade>mapCodec(i -> i.group(
                                    T.forGetter(Fade::t),
                                    opt("color", Primitives.COLOR_RGB, 0).forGetter(Fade::color),
                                    opt("in", Primitives.TICKS, 0).forGetter(Fade::in),
                                    opt("hold", Primitives.TICKS, 0).forGetter(Fade::hold),
                                    opt("out", Primitives.TICKS, 0).forGetter(Fade::out))
                            .apply(i, Fade::new)))
            .add(
                    "flash",
                    RecordCodecBuilder.<Flash>mapCodec(i -> i.group(
                                    T.forGetter(Flash::t),
                                    opt("color", Primitives.COLOR_RGB, 0xFFFFFF).forGetter(Flash::color),
                                    req("ticks", Primitives.intRange(1, 1200)).forGetter(Flash::ticks))
                            .apply(i, Flash::new)))
            .add(
                    "particle",
                    RecordCodecBuilder.<Particle>mapCodec(i -> i.group(
                                    T.forGetter(Particle::t),
                                    req("particle", Primitives.ID).forGetter(Particle::particle),
                                    req("pos", V3.CODEC).forGetter(Particle::pos),
                                    opt("count", Primitives.intRange(1, 1000), 1)
                                            .forGetter(Particle::count),
                                    opt("spread", Primitives.doubleRange(0, 16), 0.0)
                                            .forGetter(Particle::spread))
                            .apply(i, Particle::new)))
            .add(
                    "set",
                    RecordCodecBuilder.<SetVar>mapCodec(i -> i.group(
                                    T.forGetter(SetVar::t),
                                    req("var", Primitives.ID).forGetter(SetVar::var),
                                    opt("op", Enums.SetOp.CODEC, Enums.SetOp.ASSIGN)
                                            .forGetter(SetVar::op),
                                    req("value", ExprCodec.CODEC).forGetter(SetVar::value))
                            .apply(i, SetVar::new)))
            .add(
                    "hold",
                    RecordCodecBuilder.<Hold>mapCodec(i -> i.group(
                                    T.forGetter(Hold::t),
                                    req("actor", Primitives.LOCAL).forGetter(Hold::actor),
                                    req("item", Primitives.ID).forGetter(Hold::item),
                                    opt("off", Codec.BOOL, false).forGetter(Hold::off))
                            .apply(i, Hold::new)))
            .add(
                    "touch",
                    RecordCodecBuilder.<Touch>mapCodec(i -> i.group(
                                    T.forGetter(Touch::t),
                                    req("actor", Primitives.LOCAL).forGetter(Touch::actor),
                                    opt("hand", Contact.Hand.CODEC, Contact.Hand.RIGHT)
                                            .forGetter(Touch::hand),
                                    opt("to", Primitives.LOCAL).forGetter(Touch::to),
                                    opt("at", Contact.CODEC, Contact.RIGHT_SHOULDER)
                                            .forGetter(Touch::at),
                                    opt("pos", V3.CODEC).forGetter(Touch::pos),
                                    opt("offset", V3.CODEC, V3.ZERO).forGetter(Touch::offset),
                                    opt("mutual", Codec.BOOL, false).forGetter(Touch::mutual),
                                    req("ticks", Primitives.intRange(1, 72000)).forGetter(Touch::ticks),
                                    opt("blend", Primitives.intRange(0, 100), 8).forGetter(Touch::blend))
                            .apply(i, Touch::new)))
            .add(
                    "dialogue",
                    RecordCodecBuilder.<Dialogue>mapCodec(i -> i.group(
                                    T.forGetter(Dialogue::t),
                                    req("dialogue", Primitives.ID).forGetter(Dialogue::dialogue),
                                    opt("wait", Codec.BOOL, true).forGetter(Dialogue::await))
                            .apply(i, Dialogue::new)))
            .add(
                    "checkpoint",
                    RecordCodecBuilder.<Checkpoint>mapCodec(i -> i.group(
                                    T.forGetter(Checkpoint::t),
                                    req("name", Primitives.LOCAL).forGetter(Checkpoint::name))
                            .apply(i, Checkpoint::new)))
            .build();

    public static final Codec<TrackKey> EVENT = EVENT_DISPATCH.<TrackKey>xmap(k -> k, k -> (Event) k);

    private static final Codec<World> WORLD_DISPATCH = DispatchCodec.<World>builder("action", World::action)
            .add(
                    "time",
                    RecordCodecBuilder.<Time>mapCodec(i -> i.group(
                                    T.forGetter(Time::t),
                                    req("time", Primitives.intRange(0, 23999)).forGetter(Time::time))
                            .apply(i, Time::new)))
            .add(
                    "weather",
                    RecordCodecBuilder.<WeatherKey>mapCodec(i -> i.group(
                                    T.forGetter(WeatherKey::t),
                                    req("weather", Enums.Weather.CODEC).forGetter(WeatherKey::weather))
                            .apply(i, WeatherKey::new)))
            .add(
                    "block",
                    RecordCodecBuilder.<Block>mapCodec(i -> i.group(
                                    T.forGetter(Block::t),
                                    req("pos", V3.CODEC).forGetter(Block::pos),
                                    req("block", Codec.STRING).forGetter(Block::block))
                            .apply(i, Block::new)))
            .build();

    public static final Codec<TrackKey> WORLD = WORLD_DISPATCH.<TrackKey>xmap(k -> k, k -> (World) k);
}
