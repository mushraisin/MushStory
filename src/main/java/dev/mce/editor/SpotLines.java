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

    /** What lies so many degrees to both sides of a way. */
    void fan(Vec3 middle, double radius, double yaw, double sides, int color) {
        java.util.List<Vec3> edge = new java.util.ArrayList<>(java.util.List.of(middle));
        for (int n = -12; n <= 12; n++) edge.add(middle.add(Vec3.directionFromRotation(0, (float) (yaw + sides * n / 12)).scale(radius)));
        edge.add(middle);
        way(edge, 0, color);
    }

    /** From one point to the next, a little over the ground; {@code wide}: two lines so far beside it. */
    void way(java.util.List<Vec3> points, double wide, int color) {
        for (int i = 0; i < 2; i++) {
            VertexConsumer to = buffers.getBuffer(BOTH[i]);
            for (int n = 1; n < points.size(); n++) {
                Vec3 a = points.get(n - 1).add(0, 0.08, 0), b = points.get(n).add(0, 0.08, 0), d = b.subtract(a);
                if (d.lengthSqr() < 1e-4) continue;
                Vec3 side = new Vec3(-d.z, 0, d.x).normalize().scale(wide);
                line(to, a.add(side), b.add(side), color, SEEN[i]);
                if (wide > 0) line(to, a.subtract(side), b.subtract(side), color, SEEN[i]);
            }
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
