package dev.mce.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.ui.Bounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Writes down where words and frames are while a self-test runs, for {@link Bounds}. */
@Mixin(GuiGraphics.class)
abstract class GuiGraphicsMixin implements Bounds.Drawn {
    @Shadow
    @Final
    private PoseStack pose;

    @Unique
    private final List<Bounds.Box> mce$boxes = new ArrayList<>();

    @Shadow
    public abstract boolean containsPointInScissor(int x, int y);

    @Override
    public List<Bounds.Box> mce$boxes() {
        return mce$boxes;
    }

    @Override
    public void mce$box(String what, float x0, float y0, float x1, float y1) {
        mce$put(what, null, x0, y0, x1, y1);
    }

    @Unique
    private void mce$put(String what, String words, float x0, float y0, float x1, float y1) {
        Vector3f a = pose.last().pose().transformPosition(new Vector3f(x0, y0, 0));
        Vector3f b = pose.last().pose().transformPosition(new Vector3f(x1, y1, 0));
        // what a list hides at its ends is not seen
        if (!containsPointInScissor((int) a.x, (int) a.y)
                || !containsPointInScissor((int) b.x - 1, (int) b.y - 1)) return;
        mce$boxes.add(new Bounds.Box(what, words, a.x, a.y, b.x, b.y));
    }

    @Unique
    private void mce$words(Font font, String s, int width, float x, float y, int color) {
        boolean seen = (color >>> 24) == 0 || (color >>> 24) > 24; // without alpha it is solid
        if (seen && !s.isBlank()) mce$put("", s, x, y, x + width - 1, y + Bounds.high(s));
    }

    @Inject(method = "flush", at = @At("HEAD"))
    private void mce$sent(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        Bounds.sent++;
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At("HEAD"))
    private void mce$string(
            Font font, String s, float x, float y, int color, boolean shadow, CallbackInfoReturnable<Integer> ci) {
        if (Bounds.ON && s != null) mce$words(font, s, font.width(s), x, y, color);
    }

    @Inject(
            method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I",
            at = @At("HEAD"))
    private void mce$sequence(
            Font font,
            FormattedCharSequence s,
            float x,
            float y,
            int color,
            boolean shadow,
            CallbackInfoReturnable<Integer> ci) {
        if (!Bounds.ON) return;
        StringBuilder all = new StringBuilder();
        s.accept((i, style, c) -> {
            all.appendCodePoint(c);
            return true;
        });
        mce$words(font, all.toString(), font.width(s), x, y, color);
    }
}
