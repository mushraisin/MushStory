package dev.mce.client.mixin;

import dev.mce.client.HandLightEvent;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A light in the hand lights the hand too (D111). */
@Mixin(ItemInHandRenderer.class)
abstract class HandLightMixin {
    @ModifyVariable(method = "renderHandsWithItems", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int mce$light(int packed) {
        int more = NeoForge.EVENT_BUS.post(new HandLightEvent()).light;
        return LightTexture.pack(Math.max(LightTexture.block(packed), more), LightTexture.sky(packed));
    }
}
