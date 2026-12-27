package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mce.client.ui.CutWindow;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Leaves out the part of a window with the slots of the player, whatever mod it is of (D103): the window draws itself as
 * ever, once down to the line and once more moved up, so that its own lower edge ends it.
 */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin implements CutWindow {
    @Unique
    private static final int mce$EDGE = 7;

    @Unique
    private int mce$cut = -1;

    @Unique
    private int mce$label;

    @Shadow
    protected int imageHeight;

    @Shadow
    protected int inventoryLabelY;

    @Shadow
    protected int slotColor;

    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Override
    public void mce$cut(int y) {
        if (mce$cut < 0) mce$label = inventoryLabelY;
        mce$cut = y;
        inventoryLabelY = y < 0 ? mce$label : 10000; // the word above the slots goes with them
        slotColor = y < 0 ? 0x80FFFFFF : 0x48FFD68C;
    }

    @Unique
    private boolean mce$hides(Slot s) {
        return mce$cut >= 0 && s.container instanceof Inventory && s.getContainerSlot() < Inventory.INVENTORY_SIZE;
    }

    @WrapOperation(
            method = "renderBackground",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V"))
    private void mce$background(
            AbstractContainerScreen<?> self, GuiGraphics g, float partial, int mx, int my, Operation<Void> usual) {
        if (mce$cut < 0) {
            usual.call(self, g, partial, mx, my);
            return;
        }
        int line = topPos + mce$cut;
        g.enableScissor(0, 0, g.guiWidth(), line);
        usual.call(self, g, partial, mx, my);
        g.disableScissor();
        g.enableScissor(0, line, g.guiWidth(), line + mce$EDGE);
        g.pose().pushPose();
        g.pose().translate(0, mce$cut + mce$EDGE - imageHeight, 0);
        usual.call(self, g, partial, mx, my);
        g.pose().popPose();
        g.disableScissor();
    }

    @WrapOperation(
            method = "render",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V"))
    private void mce$labels(
            AbstractContainerScreen<?> self, GuiGraphics g, int mx, int my, Operation<Void> usual) {
        if (mce$cut >= 0) g.enableScissor(0, 0, g.guiWidth(), topPos + mce$cut);
        usual.call(self, g, mx, my);
        if (mce$cut >= 0) g.disableScissor();
    }

    @Inject(method = "renderSlot", at = @At("HEAD"), cancellable = true)
    private void mce$slot(GuiGraphics g, Slot s, CallbackInfo ci) {
        if (mce$hides(s)) ci.cancel();
    }

    @Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
    private void mce$hovering(Slot s, double x, double y, CallbackInfoReturnable<Boolean> ci) {
        if (mce$hides(s)) ci.setReturnValue(false);
    }
}
