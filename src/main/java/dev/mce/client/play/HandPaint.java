package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The right hand of the player before their own eyes, held out to a place (D117). */
final class HandPaint {
    /** Where the elbow is, from the eyes: right, up, back. */
    private static final Vector3f ELBOW = new Vector3f(0.62f, -0.98f, -0.05f);
    /** From the shoulder of the model to the fingers. */
    private static final float LONG = 10 / 16f, SIZE = 0.9f;

    private HandPaint() {}

    /**
     * @param hand where the fingers are, from the eyes
     * @param thing what lies on them
     * @param large how large it is
     */
    static void draw(
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            Vector3f hand,
            ItemStack thing,
            float large,
            float turn) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        Vector3f way = new Vector3f(hand).sub(ELBOW).normalize();
        pose.pushPose();
        pose.translate(hand.x, hand.y, hand.z);
        pose.pushPose();
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way));
        pose.mulPose(Axis.YP.rotationDegrees(168)); // the palm is up
        pose.scale(SIZE, SIZE, SIZE);
        pose.translate(5 / 16f, -LONG - 2 / 16f, 0);
        if (mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r)
            r.renderRightHand(pose, buffers, light, p);
        pose.popPose();
        if (!thing.isEmpty()) {
            pose.translate(-0.01f, 0.07f + large * 0.36f, -0.02f);
            pose.mulPose(Axis.YP.rotationDegrees(turn));
            pose.scale(large, large, large);
            mc.getItemRenderer()
                    .renderStatic(
                            p,
                            thing,
                            ItemDisplayContext.FIXED,
                            false,
                            pose,
                            buffers,
                            p.level(),
                            light,
                            OverlayTexture.NO_OVERLAY,
                            0);
        }
        pose.popPose();
    }
}
