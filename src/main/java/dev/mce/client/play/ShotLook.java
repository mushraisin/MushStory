package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.ui.Cuboids;
import dev.mce.runtime.power.Shot;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws what a large weapon has shot, as its machine says (D283). */
public final class ShotLook extends EntityRenderer<Shot> {
    public ShotLook(EntityRendererProvider.Context c) {
        super(c);
    }

    @Override
    public void render(Shot s, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, s.getBbHeight() / 2, 0);
        // a thing that flies has its angles the other way round
        pose.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial, s.yRotO, s.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.rotLerp(partial, s.xRotO, s.getXRot())));
        Machine.of(s.look()).shot(pose, buffers.getBuffer(Cuboids.world()), light);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(Shot s) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
