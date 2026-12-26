package dev.mce.client.mixin;

import dev.mce.client.sound.StorySoundEvent;
import dev.mce.runtime.story.StorySounds;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The file of a sound of a story came over the network, not with a resource pack (D64). */
@Mixin(SoundBufferLibrary.class)
abstract class SoundBufferLibraryMixin {
    @Inject(method = "getStream", at = @At("HEAD"), cancellable = true)
    private void mce$open(
            ResourceLocation file, boolean looping, CallbackInfoReturnable<CompletableFuture<AudioStream>> ci) {
        if (!file.getPath().startsWith("sounds/" + StorySounds.DIR)) return;
        String id = Sound.SOUND_LISTER.fileToId(file).toString();
        var stream = NeoForge.EVENT_BUS.post(new StorySoundEvent.Open(id, looping)).stream;
        if (stream != null) ci.setReturnValue(stream);
    }
}
