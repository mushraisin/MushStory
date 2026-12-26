package dev.mce.client.dialogue;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/** The head of a player as a body, with their own skin (D123). */
final class HeadPicture {
    private HeadPicture() {}

    /**
     * @param size how high the head is
     * @param yaw to the right of the picture, degrees; {@code pitch} down
     * @param light 0..1
     */
    static void draw(GuiGraphics g, float cx, float cy, float size, float yaw, float pitch, float light, float alpha) {
        AbstractClientPlayer me = Minecraft.getInstance().player;
        if (me == null
                || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(me) instanceof PlayerRenderer r))
            return;
        PlayerModel<AbstractClientPlayer> model = r.getModel();
        g.flush();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 60);
        pose.scale(size * 2, size * 2, -size * 2);
        pose.mulPose(Axis.XP.rotationDegrees(-7));
        Lighting.setupForEntityInInventory();
        int color = Ui.fade(Ui.mix(0xFF1B2438, 0xFFFFFFFF, light), alpha);
        VertexConsumer to = g.bufferSource()
                .getBuffer(RenderType.entityTranslucent(me.getSkin().texture()));
        for (ModelPart part : new ModelPart[] {model.head, model.hat}) {
            var was = part.storePose();
            boolean seen = part.visible;
            part.setPos(0, 0, 0);
            part.setRotation(pitch * Mth.DEG_TO_RAD, -yaw * Mth.DEG_TO_RAD, 0);
            part.visible = true;
            pose.pushPose();
            pose.translate(0, 0.25, 0); // turned around its neck, drawn around its middle
            part.render(pose, to, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
            pose.popPose();
            part.loadPose(was);
            part.visible = seen;
        }
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }
}
