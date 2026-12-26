package dev.mce.runtime.mixin;

import dev.mce.MceServices;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A lamp the story has put out gives no light, whichever mod it is from (D95). */
@Mixin(BlockLightEngine.class)
abstract class BlockLightEngineMixin extends LightEngine {
    private BlockLightEngineMixin(LightChunkGetter chunks) {
        super(chunks, null);
    }

    @Inject(method = "getEmission", at = @At("RETURN"), cancellable = true)
    private void mce$dark(long at, BlockState state, CallbackInfoReturnable<Integer> ci) {
        if (ci.getReturnValueI() > 0
                && chunkSource.getLevel() instanceof Level level
                && MceServices.lamps().dark(level, BlockPos.of(at))) ci.setReturnValue(0);
    }
}
