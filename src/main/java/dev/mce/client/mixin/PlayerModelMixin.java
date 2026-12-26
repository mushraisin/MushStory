package dev.mce.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.anim.Fold;
import dev.mce.client.anim.Folds;
import dev.mce.runtime.anim.Build;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A held item follows the forearm (D24); joints are where the form of the body has them
 * (D217, D218) before animations move them.
 */
@Mixin(value = PlayerModel.class, priority = 900)
abstract class PlayerModelMixin implements Folds.Formed {
    @Unique
    private Build mce$build = Build.USUAL;

    /** Another one than usual has moved the joints since they were put back. */
    @Unique
    private boolean mce$moved;

    @Override
    public void mce$build(Build build) {
        mce$build = build;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void mce$arms(
            LivingEntity who, float limb, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        if (mce$moved || mce$build != Build.USUAL) Folds.stand(model, mce$build);
        mce$moved = mce$build != Build.USUAL;
        Folds.arms(model);
    }

    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void mce$hand(HumanoidArm side, PoseStack pose, CallbackInfo ci) {
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        Object arm = side == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        Fold fold = ((Fold.Holder) arm).mce$fold();
        if (fold != null) fold.follow(pose);
        pose.translate(0, (mce$build.body() - 1) * 10 / 16, 0); // the hand of a longer arm is lower
    }
}
