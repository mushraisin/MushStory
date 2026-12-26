package dev.mce.runtime.npc;

import dev.mce.MceServices;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.keyframe.event.CustomInstructionKeyframeEvent;

/**
 * GeckoLib animation for {@code geckolib} model NPCs (D5, D12): "idle"/"walk" loops by default,
 * a story animation (scene anim key, dialogue animation node) when one is set. Animation names
 * are the path of the animation id ({@code demo:wave} plays "wave"). Custom instruction
 * keyframes {@code shake <power> <ticks>} shake the camera of players nearby.
 */
final class NpcAnimator {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final double EVENT_RANGE_SQR = 24 * 24;

    private NpcAnimator() {}

    static void register(NpcEntity npc, AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<NpcEntity> main = new AnimationController<>(npc, "main", 4, NpcAnimator::state);
        main.setCustomInstructionKeyframeHandler(NpcAnimator::instruction);
        controllers.add(main);
    }

    private static PlayState state(AnimationState<NpcEntity> state) {
        NpcEntity npc = state.getAnimatable();
        StoryAnim anim = npc.storyAnim();
        if (anim != null && !anim.name().equals("mce:none") && anim.serial() != npc.doneAnimSerial) {
            if (anim.serial() != npc.lastAnimSerial) {
                npc.lastAnimSerial = anim.serial();
                state.getController().forceAnimationReset();
            } else if (!anim.loop() && state.getController().hasAnimationFinished()) {
                npc.doneAnimSerial = anim.serial(); // back to standing or walking
                return state(state);
            }
            state.getController().setAnimationSpeed(anim.speed());
            return state.setAndContinue(
                    anim.loop()
                            ? RawAnimation.begin().thenLoop(anim.path())
                            : RawAnimation.begin().thenPlay(anim.path()));
        }
        state.getController().setAnimationSpeed(1.0);
        return state.setAndContinue(goes(state) ? WALK : IDLE);
    }

    private static void instruction(CustomInstructionKeyframeEvent<NpcEntity> event) {
        NpcEntity npc = event.getAnimatable();
        for (String part : event.getKeyframeData().getInstructions().split(";")) {
            String[] w = part.trim().split("\\s+");
            if (w.length >= 1 && w[0].equals("shake")) {
                float power = w.length > 1 ? parse(w[1], 0.4f) : 0.4f;
                int ticks = w.length > 2 ? (int) parse(w[2], 10) : 10;
                MceServices.get().clientBridge().ifPresent(b -> {
                    if (b.cameraDistanceSqr(npc.position()) <= EVENT_RANGE_SQR) b.onLocalShake(power, ticks);
                });
            }
        }
    }

    /** "id|loop|speed|serial|start", or null. */
    static StoryAnim read(String s) {
        String[] p = s.split("\\|");
        if (p.length < 5) return null;
        try {
            return new StoryAnim(
                    p[0],
                    Boolean.parseBoolean(p[1]),
                    Double.parseDouble(p[2]),
                    Integer.parseInt(p[3]),
                    Long.parseLong(p[4]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** One that hangs in the air sways, which is not going. */
    private static boolean goes(AnimationState<NpcEntity> state) {
        NpcEntity npc = state.getAnimatable();
        return npc.isNoGravity() ? npc.walkAnimation.speed() > 0.3f : state.isMoving();
    }

    private static float parse(String s, float fallback) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** No story animation is showing. */
    static boolean idle(NpcEntity npc) {
        StoryAnim a = npc.storyAnim();
        if (a == null || a.name().equals("mce:none") || a.name().equals("mce:talk")) return true;
        var def = MceServices.get().stories().current().animations().get(ResourceLocation.parse(a.name()));
        if (def == null || a.loop() || def.loop() || def.hold()) return false;
        return (npc.level().getGameTime() - a.start()) * a.speed() > def.length();
    }
}
