package dev.mce.client.mixin;

import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Marker;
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

    @Shadow
    private Entity entity;

    @Shadow
    private float eyeHeight;

    @Shadow
    private float eyeHeightOld;

    /** What carries the camera of a scene has no height: without this the player would rise from the floor after it. */
    @Inject(method = "setup", at = @At("HEAD"))
    private void mce$back(
            BlockGetter level, Entity now, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
        if (entity instanceof Marker && !(now instanceof Marker)) eyeHeight = eyeHeightOld = now.getEyeHeight();
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void mce$placed(
            BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new CameraPlacedEvent((Camera) (Object) this, partial, (pos, yaw, pitch) -> {
            setRotation(yaw, pitch);
            setPosition(pos.x, pos.y, pos.z);
        }));
    }
}
