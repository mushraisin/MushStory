package dev.mce.runtime.mixin;

import dev.mce.runtime.bag.Carried;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In every window of the game and of other mods a slot of the player takes only what has room among the cells. */
@Mixin(Slot.class)
abstract class SlotMixin {
    @Shadow
    @Final
    public Container container;

    @Shadow
    public abstract int getContainerSlot();

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void mce$room(ItemStack s, CallbackInfoReturnable<Boolean> ci) {
        if (container instanceof Inventory of && !Carried.of(of.player).takes(of, getContainerSlot(), s))
            ci.setReturnValue(false);
    }
}
