package dev.mce.client.mixin;

import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The events of the game turn the camera but cannot move it (D69). */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void mce$placed(
            BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new CameraPlacedEvent((Camera) (Object) this, partial, (pos, yaw, pitch) -> {
            setRotation(yaw, pitch);
            setPosition(pos.x, pos.y, pos.z);
        }));
    }
}
