package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mce.MceServices;
import dev.mce.client.light.StoryLights;
import dev.mce.client.light.SunGrid;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No flame over a torch that is out (D95). Wrapped, never redirected: other mods change the same calls (D223). */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @WrapOperation(
            method = "doAnimateTick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void mce$lit(Block b, BlockState s, Level level, BlockPos at, RandomSource r, Operation<Void> usual) {
        if (!MceServices.lamps().dark(level, at)) usual.call(b, s, level, at, r);
    }

    /** The light of the sun goes another way now (D212). */
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void mce$changed(BlockPos at, BlockState was, BlockState now, int flags, CallbackInfo info) {
        SunGrid.changed(at);
        StoryLights.changed(at);
    }
}
