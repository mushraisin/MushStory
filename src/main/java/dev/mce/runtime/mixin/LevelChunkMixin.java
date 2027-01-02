package dev.mce.runtime.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.mce.runtime.save.PlayedWatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Whatever changes while somebody plays is known, so that a game can begin as it was meant (D290). */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
    @Shadow
    @Final
    Level level;

    @WrapMethod(method = "setBlockState")
    private BlockState mce$first(BlockPos pos, BlockState state, boolean moving, Operation<BlockState> original) {
        if (PlayedWatch.hears(level) && level instanceof ServerLevel s) {
            LevelChunk self = (LevelChunk) (Object) this;
            BlockState was = self.getBlockState(pos);
            if (was != state) PlayedWatch.changes(s, pos, was, was.hasBlockEntity() ? self.getBlockEntity(pos) : null);
        }
        return original.call(pos, state, moving);
    }
}
