package dev.mce.client.mixin;

import dev.mce.client.sky.PackSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skies of the mod are painted inside a shader pack, before its last passes (D193). Without Iris nothing happens. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.IrisRenderingPipeline", remap = false)
abstract class IrisPassMixin {
    /** The sky of the pack and what is solid are there, glass and water are not yet. */
    @Inject(method = "beginTranslucents", at = @At("TAIL"), remap = false, require = 0)
    private void mce$behind(CallbackInfo ci) {
        PackSky.behind();
    }

    @Inject(method = "finalizeLevelRendering", at = @At("HEAD"), remap = false, require = 0)
    private void mce$before(CallbackInfo ci) {
        PackSky.before();
    }
}
