package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mce.client.anim.Bodies;
import dev.mce.client.anim.Mannequin;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A player who plays somebody tall has long legs (D218), so they are not drawn larger as a whole, too. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @ModifyExpressionValue(
            method =
                    "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getScale()F"))
    private float mce$scale(float scale, @Local(argsOnly = true) LivingEntity who) {
        return scale != 1 && who instanceof AbstractClientPlayer && !(who instanceof Mannequin)
                ? scale / Bodies.grown(who)
                : scale;
    }
}
