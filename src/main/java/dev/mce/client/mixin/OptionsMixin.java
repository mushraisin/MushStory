package dev.mce.client.mixin;

import dev.mce.client.ClearAirEvent;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Options.class)
abstract class OptionsMixin {
    @Inject(method = "getCloudsType", at = @At("RETURN"), cancellable = true)
    private void mce$clouds(CallbackInfoReturnable<CloudStatus> info) {
        if (info.getReturnValue() != CloudStatus.OFF
                && NeoForge.EVENT_BUS.post(new ClearAirEvent()).isCanceled()) info.setReturnValue(CloudStatus.OFF);
    }
}
