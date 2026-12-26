package dev.mce.runtime.mixin;

import dev.mce.data.model.Bag;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.bag.Stowing;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A thing that comes into the bag needs a place among the cells; what has none goes into the backpack (D102). */
@Mixin(Inventory.class)
abstract class InventoryMixin {
    @Shadow
    @Final
    public Player player;

    @Shadow
    @Final
    public NonNullList<ItemStack> items;

    /** What is being put in now. */
    @Unique
    private ItemStack mce$coming;

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"))
    private void mce$comes(int slot, ItemStack s, CallbackInfoReturnable<Boolean> ci) {
        mce$coming = s;
    }

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void mce$rest(int slot, ItemStack s, CallbackInfoReturnable<Boolean> ci) {
        mce$coming = null;
        if (slot == -1 && !s.isEmpty() && Stowing.stow(player, s)) ci.setReturnValue(true);
    }

    @Inject(method = "getFreeSlot", at = @At("HEAD"), cancellable = true)
    private void mce$place(CallbackInfoReturnable<Integer> ci) {
        Carried c = Carried.of(player);
        if (mce$coming == null || c.rules() == null) return;
        Inventory self = (Inventory) (Object) this;
        for (int i = 0; i < items.size(); i++)
            if (items.get(i).isEmpty() && (i >= Carried.HAND || c.open(i)) && c.takes(self, i, mce$coming)) {
                ci.setReturnValue(i);
                return;
            }
        ci.setReturnValue(-1);
    }

    /** The wheel goes past slots the player does not have (D154). */
    @Inject(method = "swapPaint", at = @At("RETURN"))
    private void mce$past(double way, CallbackInfo ci) {
        Carried c = Carried.of(player);
        Inventory self = (Inventory) (Object) this;
        for (int i = 0; i < Carried.HAND && !c.there(self, self.selected); i++)
            self.selected = Math.floorMod(self.selected - (int) Math.signum(way), Carried.HAND);
    }

    /** What is picked with the middle button comes into one they have. */
    @Inject(method = "getSuitableHotbarSlot", at = @At("HEAD"), cancellable = true)
    private void mce$suits(CallbackInfoReturnable<Integer> ci) {
        Carried c = Carried.of(player);
        if (c.rules() == null) return;
        int held = ((Inventory) (Object) this).selected;
        for (int i = 0; i < Carried.HAND; i++) {
            int n = (held + i) % Carried.HAND;
            if (c.loop(n) == Bag.Loop.PLAIN && items.get(n).isEmpty()) {
                ci.setReturnValue(n);
                return;
            }
        }
        ci.setReturnValue(c.open(held) ? held : 0);
    }
}
