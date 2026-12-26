package dev.mce.client.mixin;

import dev.mce.client.SoundLevelEvent;
import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game has no event for the loudness and the speed of a sound that already plays (D63, D89). */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Shadow
    @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Shadow
    private float calculatePitch(SoundInstance sound) {
        throw new AssertionError();
    }

    @Inject(
            method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",
            at = @At("RETURN"),
            cancellable = true)
    private void mce$level(SoundInstance sound, CallbackInfoReturnable<Float> ci) {
        SoundLevelEvent e = NeoForge.EVENT_BUS.post(new SoundLevelEvent(sound));
        if (e.slider() >= 0) ci.setReturnValue(Math.clamp(sound.getVolume() * e.slider(), 0, 1) * e.level());
        else if (e.level() < 1) ci.setReturnValue(ci.getReturnValueF() * e.level());
    }

    @Inject(method = "calculatePitch", at = @At("RETURN"), cancellable = true)
    private void mce$speed(SoundInstance sound, CallbackInfoReturnable<Float> ci) {
        SoundLevelEvent e = NeoForge.EVENT_BUS.post(new SoundLevelEvent(sound));
        if (e.speed() < 1) ci.setReturnValue(ci.getReturnValueF() * e.speed());
    }

    @Inject(method = "updateCategoryVolume", at = @At("TAIL"))
    private void mce$speeds(SoundSource source, float volume, CallbackInfo ci) {
        instanceToChannel.forEach((sound, handle) -> {
            float speed = calculatePitch(sound);
            handle.execute(channel -> channel.setPitch(speed));
        });
    }
}
