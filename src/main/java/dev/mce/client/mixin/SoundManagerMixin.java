package dev.mce.client.mixin;

import dev.mce.client.sound.StorySoundEvent;
import dev.mce.runtime.story.StorySounds;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sounds of a story are found by their names wherever the game looks for a sound (D64). */
@Mixin(SoundManager.class)
abstract class SoundManagerMixin {
    @Inject(method = "getSoundEvent", at = @At("HEAD"), cancellable = true)
    private void mce$find(ResourceLocation id, CallbackInfoReturnable<WeighedSoundEvents> ci) {
        if (id == null || !StorySounds.is(id.getPath())) return;
        WeighedSoundEvents found = NeoForge.EVENT_BUS.post(new StorySoundEvent.Find(id.toString())).found;
        if (found != null) ci.setReturnValue(found);
    }
}
