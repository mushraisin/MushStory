package dev.mce.runtime.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How long ago the hand has struck or taken something else. */
@Mixin(LivingEntity.class)
public interface HandReady {
    @Accessor("attackStrengthTicker")
    void mce$ready(int ticks);
}
