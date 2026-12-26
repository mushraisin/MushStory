package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import java.util.Optional;

/**
 * One camera pose (DATA_FORMAT §7.3 without "t"). Either pos+rot or a target must be present; the validator checks that.
 */
public record CameraShot(
        Optional<String> shot,
        boolean cut,
        Optional<V3> pos,
        Optional<V3> rot,
        Optional<Target> target,
        V3 offset,
        boolean follow,
        double fov,
        Optional<Enums.Perspective> perspective,
        Easing ease,
        int hold,
        boolean smooth,
        double sway) {

    public static final MapCodec<CameraShot> MAP = RecordCodecBuilder.<CameraShot>mapCodec(i -> i.group(
                    opt("shot", Codec.STRING).forGetter(CameraShot::shot),
                    opt("cut", Codec.BOOL, false).forGetter(CameraShot::cut),
                    opt("pos", V3.CODEC).forGetter(CameraShot::pos),
                    opt("rot", V3.CODEC).forGetter(CameraShot::rot),
                    opt("target", Target.CODEC).forGetter(CameraShot::target),
                    opt("offset", V3.CODEC, V3.ZERO).forGetter(CameraShot::offset),
                    opt("follow", Codec.BOOL, false).forGetter(CameraShot::follow),
                    opt("fov", Primitives.doubleRange(10, 140), 70.0).forGetter(CameraShot::fov),
                    opt("perspective", Enums.Perspective.CODEC).forGetter(CameraShot::perspective),
                    opt("ease", Easing.CODEC, Easing.EASE_IN_OUT).forGetter(CameraShot::ease),
                    opt("hold", Primitives.TICKS, 0).forGetter(CameraShot::hold),
                    opt("smooth", Codec.BOOL, false).forGetter(CameraShot::smooth),
                    opt("sway", Primitives.doubleRange(0, 3), 0.0).forGetter(CameraShot::sway))
            .apply(i, CameraShot::new));
}
