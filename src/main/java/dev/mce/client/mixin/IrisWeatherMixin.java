package dev.mce.client.mixin;

import dev.mce.client.sky.PackSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Under the sky of a scene a shader pack lights the world as under clouds: its own sun is not in that sky (D193). */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
abstract class IrisWeatherMixin {
    @Inject(method = "getRainStrength", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private static void mce$clouds(CallbackInfoReturnable<Float> cir) {
        float much = PackSky.clouds();
        if (much > cir.getReturnValueF()) cir.setReturnValue(much);
    }
}
