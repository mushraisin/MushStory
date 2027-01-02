package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.SightEvent;
import dev.mce.client.light.BodyBoxes;
import dev.mce.client.sky.SunLight;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.LevelReader;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A character who is seen only through a thing before the eyes is not drawn without it (D115), nor a picture that falls where it hung (D284). */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void mce$hidden(
            Entity who, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> back) {
        if ((who instanceof NpcEntity || who instanceof HangingEntity) && NeoForge.EVENT_BUS.post(new SightEvent.Seen(who)).hidden)
            back.setReturnValue(false);
    }

    /** The parts of who is drawn are remembered for the shadows (D288). */
    @WrapMethod(method = "render")
    private <E extends Entity> void mce$parts(
            E who, double x, double y, double z, float yaw, float partial, PoseStack pose, MultiBufferSource to, int light, Operation<Void> usual) {
        BodyBoxes.begin(who, x, y, z);
        try {
            usual.call(who, x, y, z, yaw, partial, pose, to, light);
        } finally {
            BodyBoxes.end();
        }
    }

    /** Who has a shadow of the sun needs no round spot (D212). */
    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void mce$spot(
            PoseStack pose, MultiBufferSource to, Entity who, float weight, float partial, LevelReader level, float size, CallbackInfo info) {
        if (SunLight.throwsOwn(who)) info.cancel();
    }
}
