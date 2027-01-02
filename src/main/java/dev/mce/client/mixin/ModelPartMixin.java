package dev.mce.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.anim.Fold;
import dev.mce.client.light.BodyBoxes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    public boolean skipDraw;

    @Shadow
    public abstract void translateAndRotate(PoseStack pose);

    /** One for every form it has had; most parts have only their own. */
    @Unique
    private Map<Fold.Form, Fold> mce$folds;

    /** The one that is drawn now. */
    @Unique
    private Fold mce$now;

    @Unique
    private boolean mce$bent;

    @Unique
    private Fold.Form mce$form = Fold.Form.PLAIN;

    @Unique
    private Fold mce$halves(boolean upper) {
        if (mce$now != null) return mce$now;
        if (mce$folds == null) mce$folds = new HashMap<>();
        return mce$now = mce$folds.computeIfAbsent(mce$form, f -> Fold.of(cubes, upper, f));
    }

    @Override
    public void mce$fold(Vector3f turn, boolean upper) {
        mce$bent = turn != null && !cubes.isEmpty();
        if (!mce$bent) return;
        Fold halves = mce$halves(upper);
        if (halves == null) mce$bent = false;
        else halves.turn(turn);
    }

    @Override
    public void mce$form(Fold.Form form) {
        if (form.equals(mce$form)) return;
        mce$form = form;
        mce$now = null;
        mce$bent = false;
    }

    @Override
    public Fold.Form mce$form() {
        return mce$form;
    }

    @Override
    public Fold mce$fold() {
        return mce$bent ? mce$now : null;
    }

    /** For the shadows: where its boxes are now. */
    @Unique
    private void mce$parts(PoseStack pose) {
        pose.pushPose();
        translateAndRotate(pose);
        if (mce$bent) mce$halves(mce$form.upper()).boxes(pose);
        else
            for (ModelPart.Cube c : cubes)
                BodyBoxes.part(pose.last().pose(), c.minX / 16, c.minY / 16, c.minZ / 16, c.maxX / 16, c.maxY / 16, c.maxZ / 16);
        pose.popPose();
    }

    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At("HEAD"),
            cancellable = true)
    private void mce$render(PoseStack pose, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        if (BodyBoxes.looks() && visible && !skipDraw && !cubes.isEmpty()) mce$parts(pose);
        if (!mce$bent && mce$form.plain() || !visible || cubes.isEmpty()) return;
        Fold halves = mce$halves(mce$form.upper());
        if (halves == null) return;
        if (!mce$bent) halves.turn(Fold.STRAIGHT);
        pose.pushPose();
        translateAndRotate(pose);
        halves.render(pose, out, light, overlay, color);
        pose.popPose();
        ci.cancel();
    }
}
