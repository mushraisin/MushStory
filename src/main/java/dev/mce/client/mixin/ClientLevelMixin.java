package dev.mce.client.mixin;

import dev.mce.MceServices;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** No flame over a torch that is out (D95). */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Redirect(
            method = "doAnimateTick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void mce$lit(Block b, BlockState s, Level level, BlockPos at, RandomSource r) {
        if (!MceServices.lamps().dark(level, at)) b.animateTick(s, level, at, r);
    }
}
