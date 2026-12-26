package dev.mce.runtime.mixin;

import dev.mce.runtime.play.HungerRun;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Food neither heals nor runs out as in the game while there are other rules for it (D100). */
@Mixin(FoodData.class)
abstract class FoodDataMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce$rules(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer p && HungerRun.rules(p)) ci.cancel();
    }
}
