package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mce.client.SightEvent;
import dev.mce.client.SkyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Who looks through a camera sees in the dark (D115). */
@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    @Unique
    private float mce$much;

    @Unique
    private SkyEvent.Light mce$sky;

    /** The light under the sky of a scene has its colour; what a lamp lights stays warm (D186). */
    @WrapOperation(
            method = "updateLightTexture",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/DimensionSpecialEffects;adjustLightmapColors(Lnet/minecraft/client/multiplayer/ClientLevel;FFFFIILorg/joml/Vector3f;)V"))
    private void mce$colors(
            DimensionSpecialEffects effects,
            ClientLevel level,
            float partial,
            float darken,
            float flicker,
            float sky,
            int x,
            int y,
            Vector3f out,
            Operation<Void> usual) {
        usual.call(effects, level, partial, darken, flicker, sky, x, y, out);
        if (mce$sky == null || x == 0 && y == 0) mce$sky = NeoForge.EVENT_BUS.post(new SkyEvent.Light());
        if (mce$sky.soft > 0 && x < 15) mce$softer(level, LightTexture.getBrightness(level.dimensionType(), x) * flicker, out); // 15: what shines itself stays bright
        if (mce$sky.much <= 0) return;
        Vector3f tinted = new Vector3f(out).mul(mce$sky.color);
        out.lerp(tinted, mce$sky.much * (0.35f + 0.65f * y / 15f) * (1 - 0.75f * x / 15f));
    }

    /** Takes away a part of what the game has added for the light of blocks, but a little is left where the light of the lamps comes back from the walls. */
    @Unique
    private void mce$softer(ClientLevel level, float block, Vector3f out) {
        float green = block * ((block * 0.6f + 0.4f) * 0.6f + 0.4f), blue = block * (block * block * 0.6f + 0.4f);
        float k = mce$sky.soft * (level.effects().forceBrightLightmap() ? 0.25f : 0.96f); // so much of it is left in the mix of the game
        float least = 0.035f + 0.045f * block; // what comes back from the walls, it knows the way round them
        out.set(
                Math.max(out.x - block * k, Math.min(out.x, least)),
                Math.max(out.y - green * k, Math.min(out.y, least * 0.85f)),
                Math.max(out.z - blue * k, Math.min(out.z, least * 0.75f)));
    }

    @WrapOperation(
            method = "updateLightTexture",
            at =
                    @At(
                            value = "INVOKE",
                            ordinal = 0,
                            target =
                                    "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean mce$sees(LocalPlayer p, Holder<MobEffect> effect, Operation<Boolean> usual) {
        mce$much = NeoForge.EVENT_BUS.post(new SightEvent.Dark()).much;
        return mce$much > 0 || usual.call(p, effect);
    }

    @WrapOperation(
            method = "updateLightTexture",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float mce$much(LivingEntity who, float partial, Operation<Float> usual) {
        float own = who.hasEffect(MobEffects.NIGHT_VISION) ? usual.call(who, partial) : 0;
        return Math.max(own, mce$much);
    }
}
