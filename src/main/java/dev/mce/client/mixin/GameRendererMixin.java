package dev.mce.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.WorldDrawnEvent;
import dev.mce.client.ui.Covers;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No event of the game comes after the hand and before the screen, also with the screen hidden (D60); and nothing asks whether
 * the world has to be drawn behind a window that hides it all (D143).
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    /** The camera is where it should be by now, so what a window draws itself still knows where it is looked from. */
    @Inject(
            method = "renderLevel",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/LevelRenderer;prepareCullFrustum(Lnet/minecraft/world/phys/Vec3;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"),
            cancellable = true)
    private void mce$covered(DeltaTracker delta, CallbackInfo ci) {
        if (!(Minecraft.getInstance().screen instanceof Covers c) || !c.covers()) return;
        Minecraft.getInstance().getProfiler().pop();
        ci.cancel();
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void mce$drawn(DeltaTracker delta, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new WorldDrawnEvent(delta.getGameTimeDeltaPartialTick(false)));
    }

    /**
     * The blur behind a window counts on blending being off; on, whatever was drawn half transparent on the screen turns
     * into a black spot.
     */
    @Inject(method = "processBlurEffect", at = @At("HEAD"))
    private void mce$solid(float partial, CallbackInfo ci) {
        RenderSystem.disableBlend();
    }

    @Inject(method = "processBlurEffect", at = @At("RETURN"))
    private void mce$usual(float partial, CallbackInfo ci) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
