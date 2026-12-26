package dev.mce.client.mixin;

import dev.mce.client.ClearAirEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CampfireBlock.class)
abstract class CampfireBlockMixin {
    @Inject(method = "makeParticles", at = @At("HEAD"), cancellable = true)
    private static void mce$smoke(Level level, BlockPos pos, boolean signal, boolean spark, CallbackInfo info) {
        if (NeoForge.EVENT_BUS.post(new ClearAirEvent()).isCanceled()) info.cancel();
    }
}
