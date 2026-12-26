package dev.mce.runtime.mixin;

import dev.mce.runtime.story.VillagerTrades;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The same for a wandering trader (D205). */
@Mixin(WanderingTrader.class)
abstract class WanderingTraderMixin {
    @Inject(
            method = "mobInteract",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/npc/WanderingTrader;openTradingScreen(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;I)V"),
            cancellable = true)
    private void mce$shows(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
        if (player instanceof ServerPlayer p && VillagerTrades.opens(p, (WanderingTrader) (Object) this))
            ci.setReturnValue(InteractionResult.CONSUME);
    }
}
