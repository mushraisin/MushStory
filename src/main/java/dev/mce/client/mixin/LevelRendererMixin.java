package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mce.MceServices;
import dev.mce.client.SkyEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A lamp that is out does not look lit either (D95). */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void mce$clouds(CallbackInfo info) {
        if (NeoForge.EVENT_BUS.post(new SkyEvent.Clouds()).hidden) info.cancel();
    }

    @WrapOperation(
            method =
                    "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/state/BlockState;getLightEmission(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)I"))
    private static int mce$dark(BlockState s, BlockGetter in, BlockPos at, Operation<Integer> usual) {
        int light = usual.call(s, in, at);
        var level = Minecraft.getInstance().level;
        return light > 0 && level != null && mce$out(level, in, s, at) ? 0 : light;
    }

    /** The place is often the one in front of a side of the lamp, not the lamp's own. */
    @Unique
    private static boolean mce$out(Level level, BlockGetter in, BlockState s, BlockPos at) {
        if (MceServices.lamps().dark(level, at)) return true;
        if (in.getBlockState(at) == s) return false;
        for (Direction d : Direction.values()) {
            BlockPos beside = at.relative(d);
            if (MceServices.lamps().dark(level, beside) && in.getBlockState(beside) == s) return true;
        }
        return false;
    }
}
