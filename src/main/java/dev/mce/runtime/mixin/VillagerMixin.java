package dev.mce.runtime.mixin;

import dev.mce.runtime.story.VillagerTrades;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A villager who has agreed to trade shows their goods in the window of the mod (D205). */
@Mixin(Villager.class)
abstract class VillagerMixin {
    @Inject(
            method = "startTrading",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/npc/Villager;openTradingScreen(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;I)V"),
            cancellable = true)
    private void mce$shows(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer p && VillagerTrades.opens(p, (Villager) (Object) this)) ci.cancel();
    }
}
