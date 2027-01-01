package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mce.MceServices;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.stage.LightBlock;
import dev.mce.runtime.stage.LightEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The lights in the air (D235): all that are near shine, and who holds one sees where they hang and where they look. */
final class AirLights implements BlockEntityRenderer<LightEntity> {
    private static final double FAR = 72;
    private static final int RIM = 16;

    private final StoryLights lights;

    AirLights(StoryLights lights) {
        this.lights = lights;
    }

    void onStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || LightEntity.LOADED.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        Vec3 eye = e.getCamera().getPosition();
        LightEntity.LOADED.removeIf(l -> l.getLevel() != level);
        for (LightEntity l : LightEntity.LOADED) {
            Vec3 at = Vec3.atCenterOf(l.getBlockPos()).subtract(eye);
            Lamp lamp = l.shine().lamp();
            double far = at.length() - lamp.range();
            if (far > FAR || MceServices.lamps().dark(level, l.getBlockPos())) continue;
            float there = Mth.clamp((float) (FAR - far) / 12, 0, 1); // it does not jump into the picture
            lights.add(l, at.toVector3f(), l.shine().way().toVector3f(), there < 1 ? lamp.with(lamp.power() * there, lamp.color()) : lamp);
        }
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public AABB getRenderBoundingBox(LightEntity l) {
        return new AABB(l.getBlockPos()).inflate(3);
    }

    @Override
    public void render(LightEntity l, float partial, PoseStack pose, MultiBufferSource to, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        if (!LightBlock.held(mc.player)) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        if (l.shine().lamp().cone().isPresent()) beam(l.shine(), pose, to.getBuffer(RenderType.lines()));
        pose.mulPose(mc.gameRenderer.getMainCamera().rotation());
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(0.5f, 0.5f, 0.5f);
        mc.getItemRenderer()
                .renderStatic(
                        LightBlock.item().getDefaultInstance(),
                        ItemDisplayContext.FIXED,
                        LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,
                        pose,
                        to,
                        l.getLevel(),
                        0);
        pose.popPose();
    }

    /** The rim of what a beam lights, not farther than two blocks. */
    private static void beam(LightEntity.Shine s, PoseStack pose, VertexConsumer to) {
        Vec3 way = s.way(), side = (Math.abs(way.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(way).normalize(), up = way.cross(side);
        double half = Math.toRadians(s.lamp().cone().orElse(90.0) / 2), deep = 2 * Math.cos(half), wide = 2 * Math.sin(half);
        Vec3 last = null;
        for (int i = 0; i <= RIM; i++) {
            double a = Math.PI * 2 * i / RIM;
            Vec3 p = way.scale(deep).add(side.scale(Math.cos(a) * wide)).add(up.scale(Math.sin(a) * wide));
            if (last != null) line(pose, to, last, p, s.lamp().color());
            if (i % (RIM / 4) == 0) line(pose, to, way.scale(0.3), p, s.lamp().color());
            last = p;
        }
    }

    private static void line(PoseStack pose, VertexConsumer to, Vec3 a, Vec3 b, int color) {
        Vec3 n = b.subtract(a).normalize();
        for (Vec3 p : new Vec3[] {a, b})
            to.addVertex(pose.last(), (float) p.x, (float) p.y, (float) p.z)
                    .setColor(0xFF000000 | color)
                    .setNormal(pose.last(), (float) n.x, (float) n.y, (float) n.z);
    }
}
