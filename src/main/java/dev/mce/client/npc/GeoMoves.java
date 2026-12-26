package dev.mce.client.npc;

import dev.mce.client.anim.OwnMove;
import java.util.List;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.EasingType;
import software.bernie.geckolib.animation.keyframe.AnimationPoint;
import software.bernie.geckolib.animation.keyframe.BoneAnimation;
import software.bernie.geckolib.animation.keyframe.Keyframe;
import software.bernie.geckolib.animation.keyframe.KeyframeStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.math.MathValue;
import software.bernie.geckolib.loading.math.value.Constant;

/**
 * Puts the bones of a model where an animation has them at an exact moment (D59). GeckoLib itself only plays
 * forward; a scene can be stopped, turned back and looked at from the middle.
 */
final class GeoMoves {
    private static final double FADE = 5;

    private GeoMoves() {}

    /** The moment inside the animation, or below zero when it is over and gone. */
    static double moment(OwnMove m, Animation a) {
        double length = Math.max(a.length(), 0.01), t = m.rounds() ? m.time() * length : m.time();
        if (m.loop() || a.loopType() == Animation.LoopType.LOOP) return t - Math.floor(t / length) * length;
        if (t <= length || a.loopType() == Animation.LoopType.HOLD_ON_LAST_FRAME) return Math.min(t, length);
        return t < length + FADE ? length : -1;
    }

    /** An animation that is over lets the bones go little by little. */
    static float weight(OwnMove m, Animation a) {
        boolean stays = m.loop() || m.rounds() || a.loopType() != Animation.LoopType.PLAY_ONCE;
        double over = stays ? 0 : (m.time() - a.length()) / FADE;
        return m.weight() * (float) (1 - Math.clamp(over, 0, 1));
    }

    static void apply(OwnMove m, Animation a, GeoBones bones) {
        double t = moment(m, a);
        float w = weight(m, a);
        if (t < 0 || w <= 0) return;
        for (BoneAnimation b : a.boneAnimations()) {
            GeoBone bone = bones.any(b.boneName());
            if (bone == null) continue;
            var rest = bone.getInitialSnapshot();
            var r = b.rotationKeyFrames();
            if (has(r))
                bone.updateRotation(
                        Mth.lerp(w, bone.getRotX(), rest.getRotX() + at(r.xKeyframes(), t, -1)),
                        Mth.lerp(w, bone.getRotY(), rest.getRotY() + at(r.yKeyframes(), t, -1)),
                        Mth.lerp(w, bone.getRotZ(), rest.getRotZ() + at(r.zKeyframes(), t, 1)));
            var p = b.positionKeyFrames();
            if (has(p))
                bone.updatePosition(
                        Mth.lerp(w, bone.getPosX(), at(p.xKeyframes(), t, 0)),
                        Mth.lerp(w, bone.getPosY(), at(p.yKeyframes(), t, 0)),
                        Mth.lerp(w, bone.getPosZ(), at(p.zKeyframes(), t, 0)));
            var s = b.scaleKeyFrames();
            if (has(s))
                bone.updateScale(
                        Mth.lerp(w, bone.getScaleX(), at(s.xKeyframes(), t, 0)),
                        Mth.lerp(w, bone.getScaleY(), at(s.yKeyframes(), t, 0)),
                        Mth.lerp(w, bone.getScaleZ(), at(s.zKeyframes(), t, 0)));
        }
    }

    private static boolean has(KeyframeStack<?> s) {
        return !s.xKeyframes().isEmpty();
    }

    /** @param turn the sign of an angle; numbers are radians already, formulas still give degrees; 0: no angle */
    private static float at(List<Keyframe<MathValue>> keys, double t, int turn) {
        double start = 0;
        for (int i = 0; i < keys.size(); i++) {
            Keyframe<MathValue> k = keys.get(i);
            if (t > start + k.length() && i + 1 < keys.size()) {
                start += k.length();
                continue;
            }
            double from = value(k.startValue(), turn), to = value(k.endValue(), turn);
            double now = Math.min(t - start, k.length());
            return (float) EasingType.lerpWithOverride(new AnimationPoint(k, now, k.length(), from, to), null);
        }
        return 0;
    }

    private static double value(MathValue v, int turn) {
        return turn == 0 || v instanceof Constant ? v.get() : Math.toRadians(v.get()) * turn;
    }
}
