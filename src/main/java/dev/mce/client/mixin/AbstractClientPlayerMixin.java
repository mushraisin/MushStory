package dev.mce.client.mixin;

import dev.mce.client.GuiseEvent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A player who plays a character of the story looks like them (D91). */
@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void mce$guise(CallbackInfoReturnable<PlayerSkin> ci) {
        var look = NeoForge.EVENT_BUS
                .post(new GuiseEvent(((AbstractClientPlayer) (Object) this).getUUID()))
                .look();
        if (look == null || look.skin() == null) return;
        PlayerSkin own = ci.getReturnValue();
        ci.setReturnValue(new PlayerSkin(
                look.skin(),
                own.textureUrl(),
                null,
                null,
                look.slim() ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE,
                own.secure()));
    }
}
