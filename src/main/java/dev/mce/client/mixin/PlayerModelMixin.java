package dev.mce.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.anim.Fold;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A held item follows the forearm (D24). */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void mce$hand(HumanoidArm side, PoseStack pose, CallbackInfo ci) {
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        Object arm = side == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        Fold fold = ((Fold.Holder) arm).mce$fold();
        if (fold != null) fold.follow(pose);
    }
}
