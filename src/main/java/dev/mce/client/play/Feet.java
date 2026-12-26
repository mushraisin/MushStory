package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Footprints of light on the ground. */
final class Feet {
    static final double STEP = 0.72, FAR = 40;

    /** @param size 1 is a person */
    record Foot(Vec3 at, float yaw, float size) {}

    private Feet() {}

    /** The next one of a walk, a little to one side. */
    static Foot step(Vec3 at, float yaw, boolean left, float size) {
        double side = (left ? 0.14 : -0.14) * size;
        return new Foot(at.add(Math.cos(yaw) * side, 0, Math.sin(yaw) * side), yaw, size);
    }

    /** The sole and the heel, with a soft light under them. */
    static void draw(VertexConsumer c, PoseStack pose, Foot f, Vec3 eye, int color, float alpha) {
        double y = ground(f.at) - eye.y + 0.02;
        patch(c, pose, f, eye, y, 0, 0.17, 0.3, color, alpha * 0.34f);
        patch(c, pose, f, eye, y + 0.004, 0.055, 0.058, 0.095, color, alpha);
        patch(c, pose, f, eye, y + 0.004, -0.105, 0.045, 0.045, color, alpha);
    }

    private static void patch(
            VertexConsumer c,
            PoseStack pose,
            Foot f,
            Vec3 eye,
            double y,
            double on,
            double w,
            double l,
            int color,
            float alpha) {
        double sin = Math.sin(f.yaw), cos = Math.cos(f.yaw);
        int argb = Ui.fade(0xFF000000 | color, alpha);
        int[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int[] k : corners) {
            double a = k[0] * w * f.size, b = (on + k[1] * l) * f.size;
            c.addVertex(pose.last(), (float) (f.at.x - eye.x + a * cos - b * sin), (float) y, (float)
                            (f.at.z - eye.z + a * sin + b * cos))
                    .setColor(argb);
        }
    }

    private static double ground(Vec3 at) {
        var level = Minecraft.getInstance().level;
        BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy >= -2; dy--) {
            b.set(Mth.floor(at.x), Mth.floor(at.y + 0.01) + dy, Mth.floor(at.z));
            var shape = level.getBlockState(b).getCollisionShape(level, b);
            if (!shape.isEmpty() && b.getY() + shape.max(Direction.Axis.Y) < at.y + 1.3)
                return b.getY() + shape.max(Direction.Axis.Y);
        }
        return at.y;
    }
}
