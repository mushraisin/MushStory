package dev.mce.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.SightEvent;
import dev.mce.client.sky.SunLight;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A character who is seen only through a thing before the eyes is not drawn without it (D115). */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void mce$hidden(
            Entity who, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> back) {
        if (who instanceof NpcEntity && NeoForge.EVENT_BUS.post(new SightEvent.Seen(who)).hidden)
            back.setReturnValue(false);
    }

    /** Who has a shadow of the sun needs no round spot (D212). */
    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void mce$spot(
            PoseStack pose, MultiBufferSource to, Entity who, float weight, float partial, LevelReader level, float size, CallbackInfo info) {
        if (SunLight.throwsOwn(who)) info.cancel();
    }
}
