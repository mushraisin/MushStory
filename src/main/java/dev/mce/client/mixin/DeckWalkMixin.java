package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mce.client.scene.Decks;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever stands on something that moves does not walk (D276). */
@Mixin(LivingEntity.class)
abstract class DeckWalkMixin {
    @WrapOperation(
            method = "calculateEntityAnimation",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;updateWalkAnimation(F)V"))
    private void mce$still(LivingEntity who, float moved, Operation<Void> usual) {
        usual.call(who, Decks.rides(who) ? (float) Decks.went(who).horizontalDistance() : moved);
    }
}
