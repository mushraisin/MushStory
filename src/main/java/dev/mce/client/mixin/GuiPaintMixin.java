package dev.mce.client.mixin;

import dev.mce.client.ui.Paints;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Windows of the game and of other mods in the colours of the style, see {@link Paints}. */
@Mixin(GuiGraphics.class)
abstract class GuiPaintMixin implements Paints.Painted {
    @Unique
    private Paints mce$paint;

    @Override
    public void mce$paint(Paints p) {
        mce$paint = p;
    }

    @ModifyVariable(method = "innerBlit*", at = @At("HEAD"), argsOnly = true)
    private ResourceLocation mce$picture(ResourceLocation of) {
        return mce$paint == null ? of : mce$paint.picture(of);
    }

    @ModifyVariable(
            method = {
                "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I",
                "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I"
            },
            at = @At("HEAD"),
            argsOnly = true)
    private int mce$words(int color) {
        return mce$paint == null ? color : mce$paint.words(color);
    }
}
