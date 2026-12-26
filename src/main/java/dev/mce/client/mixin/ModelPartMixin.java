package dev.mce.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.anim.Fold;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws a bent part as two halves (D24). A part that never bends costs one null check. */
@Mixin(value = ModelPart.class, priority = 1500)
abstract class ModelPartMixin implements Fold.Holder {
    @Shadow
    @Final
    private List<ModelPart.Cube> cubes;

    @Shadow
    public boolean visible;

    @Shadow
    public abstract void translateAndRotate(PoseStack pose);

    @Unique
    private Fold mce$halves;

    @Unique
    private boolean mce$cut;

    @Unique
    private boolean mce$bent;

    @Override
    public void mce$fold(Vector3f turn, boolean upper) {
        mce$bent = turn != null;
        if (turn == null) return;
        if (!mce$cut) {
            mce$cut = true;
            mce$halves = Fold.of(cubes, upper);
        }
        if (mce$halves != null) mce$halves.turn(turn);
    }

    @Override
    public Fold mce$fold() {
        return mce$bent ? mce$halves : null;
    }

    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At("HEAD"),
            cancellable = true)
    private void mce$render(PoseStack pose, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        if (!mce$bent || mce$halves == null || !visible) return;
        pose.pushPose();
        translateAndRotate(pose);
        mce$halves.render(pose, out, light, overlay, color);
        pose.popPose();
        ci.cancel();
    }
}
