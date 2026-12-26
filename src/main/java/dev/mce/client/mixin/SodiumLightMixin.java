package dev.mce.client.mixin;

import dev.mce.MceServices;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sodium works out the light of blocks itself: a lamp that is out is dark there too (D95, D192). Without it nothing happens. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.model.light.data.LightDataAccess", remap = false)
abstract class SodiumLightMixin {
    /** The light the block gives itself, the last of its own locals in 0.6 to 0.8. */
    @ModifyVariable(method = "compute(III)I", at = @At("STORE"), index = 11, remap = false, require = 0)
    private int mce$out(int light, int x, int y, int z) {
        return light > 0 && mce$dark(x, y, z) ? 0 : light;
    }

    @Unique
    private static boolean mce$dark(int x, int y, int z) {
        var level = Minecraft.getInstance().level;
        return level != null && MceServices.lamps().dark(level, new BlockPos(x, y, z));
    }
}
