package dev.mce.editor;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Boxes and rings around places of the world: bright in the open, faint behind walls (D142). */
final class SpotLines {
    private static final int ROUND = 64;

    private static final class Through extends RenderStateShard {
        private static final RenderType TYPE = RenderType.create(
                "mce_lines_through",
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES,
                1536,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(OptionalDouble.empty()))
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(GREATER_DEPTH_TEST) // only what is hidden
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Through() {
            super("", () -> {}, () -> {});
        }
    }

    private static final RenderType[] BOTH = {Through.TYPE, RenderType.lines()};
    private static final float[] SEEN = {0.6f, 1};

    private final PoseStack pose;
    private final MultiBufferSource.BufferSource buffers =
            Minecraft.getInstance().renderBuffers().bufferSource();

    SpotLines(RenderLevelStageEvent e) {
        Vec3 eye = e.getCamera().getPosition();
        pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
    }

    private static float part(int argb, int shift) {
        return (argb >> shift & 0xFF) / 255f;
    }

    void box(AABB at, int color) {
        for (int i = 0; i < 2; i++)
            LevelRenderer.renderLineBox(
                    pose,
                    buffers.getBuffer(BOTH[i]),
                    at.inflate(0.012),
                    part(color, 16),
                    part(color, 8),
                    part(color, 0),
                    SEEN[i]);
    }

    /** Round about a place, just over the ground, with a post in the middle. */
    void ring(Vec3 middle, double radius, int color) {
        for (int i = 0; i < 2; i++) {
            VertexConsumer to = buffers.getBuffer(BOTH[i]);
            for (int n = 0; n < ROUND; n++)
                line(to, on(middle, radius, n), on(middle, radius, n + 1), color, SEEN[i]);
            line(to, middle, middle.add(0, 1.8, 0), color, SEEN[i]);
        }
    }

    private static Vec3 on(Vec3 middle, double radius, int n) {
        double a = n * 2 * Math.PI / ROUND;
        return middle.add(Math.cos(a) * radius, 0.06, Math.sin(a) * radius);
    }

    private void line(VertexConsumer to, Vec3 a, Vec3 b, int color, float alpha) {
        Vec3 way = b.subtract(a).normalize();
        var last = pose.last();
        for (Vec3 v : new Vec3[] {a, b})
            to.addVertex(last, (float) v.x, (float) v.y, (float) v.z)
                    .setColor(part(color, 16), part(color, 8), part(color, 0), alpha)
                    .setNormal(last, (float) way.x, (float) way.y, (float) way.z);
    }

    void end() {
        for (RenderType t : BOTH) buffers.endBatch(t);
        pose.popPose();
    }
}
