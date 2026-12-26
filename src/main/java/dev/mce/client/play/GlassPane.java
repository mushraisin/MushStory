package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Where a mirror or a window hangs, what it looks into, and its frame (D113). */
final class GlassPane {
    /** Of a block: how far the glass is from the wall, how wide and thick the frame is. */
    private static final double DOT = 1 / 16.0, OFF = DOT;

    final boolean mirror;
    final int wide, tall;
    /** The middle of the lower edge of the glass. */
    final Vec3 at;
    /** To the right, and out of the wall. */
    final Vec3 right, out;

    private final Vec3 from, fromRight, fromOut;
    private final TextureAtlasSprite frame;
    private final String border;
    /** 0 clean, 1 old, 2 cracked. */
    final int glass;

    GlassPane(JsonObject o) {
        mirror = o.get("mirror").getAsBoolean();
        wide = o.get("wide").getAsInt();
        tall = o.get("tall").getAsInt();
        Direction look = Direction.from2DDataValue(o.get("look").getAsInt());
        out = Vec3.atLowerCornerOf(look.getOpposite().getNormal());
        right = Vec3.atLowerCornerOf(look.getClockWise().getNormal());
        at = PlayView.vec(o.getAsJsonArray("at")).add(out.scale(OFF));
        if (o.has("from")) {
            Direction way = Direction.from2DDataValue(o.get("way").getAsInt());
            // of a window: from the glass on into the other place
            fromOut = Vec3.atLowerCornerOf((mirror ? way.getOpposite() : way).getNormal());
            fromRight = Vec3.atLowerCornerOf(way.getClockWise().getNormal());
            from = PlayView.vec(o.getAsJsonArray("from"));
        } else {
            from = at;
            fromRight = right;
            fromOut = out;
        }
        border = o.get("border").getAsString();
        glass = o.get("glass").getAsInt();
        String f = o.get("frame").getAsString();
        frame = WallMesh.sprite(
                WallMesh.state(f, (mirror ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS).defaultBlockState()));
    }

    /** What stands there is drawn here: from the world to behind the glass. */
    private Matrix4f turn(Vec3 fromRight, Vec3 fromOut) {
        // columns of the pane times rows of the place
        Vec3 in = out.scale(-1);
        float[] m = new float[9];
        double[][] to = {{right.x, right.y, right.z}, {0, 1, 0}, {in.x, in.y, in.z}};
        double[][] of = {{fromRight.x, fromRight.y, fromRight.z}, {0, 1, 0}, {fromOut.x, fromOut.y, fromOut.z}};
        for (int column = 0; column < 3; column++)
            for (int row = 0; row < 3; row++)
                for (int k = 0; k < 3; k++) m[column * 3 + row] += (float) (to[k][row] * of[k][column]);
        return new Matrix4f(m[0], m[1], m[2], 0, m[3], m[4], m[5], 0, m[6], m[7], m[8], 0, 0, 0, 0, 1);
    }

    /**
     * From a point in the world that is seen in it to the eye.
     *
     * @param eye the camera
     * @param own the point is in the room where the mirror hangs, not in the one it shows
     */
    Matrix4f place(Vec3 eye, Vec3 point, boolean own) {
        Vec3 to = at.subtract(eye), p = point.subtract(own ? at : from);
        return new Matrix4f()
                .translate((float) to.x, (float) to.y, (float) to.z)
                .mul(own ? turn(right, out) : turn(fromRight, fromOut))
                .translate((float) p.x, (float) p.y, (float) p.z);
    }

    /** The other place without the way to it, see {@link #place}. */
    Matrix4f turned() {
        return turn(fromRight, fromOut);
    }

    Vector3f shift(Vec3 eye, Vec3 point) {
        return new Matrix4f(turned()).transpose().mul(place(eye, point, false)).getTranslation(new Vector3f());
    }

    /** Where the light comes from that falls into it. */
    BlockPos mouth() {
        return BlockPos.containing(from.add(fromOut.scale(0.5)).add(0, tall / 2.0, 0));
    }

    /** What of the world is before the mirror. */
    AABB before() {
        Vec3 side = right.scale(wide / 2.0 + 9);
        return new AABB(
                from.add(side).add(0, -2, 0),
                from.subtract(side).add(fromOut.scale(18)).add(0, tall + 4, 0));
    }

    boolean seenFrom(Vec3 eye) {
        return eye.subtract(at).dot(out) > 0.01;
    }

    Vec3 middle() {
        return at.add(0, tall / 2.0, 0);
    }

    AABB box() {
        return new AABB(
                        at.add(right.scale(wide / 2.0)),
                        at.subtract(right.scale(wide / 2.0)).add(0, tall, 0))
                .inflate(0.2);
    }

    /** The point of the glass a look meets, or null. */
    Vec3 met(Vec3 eye, Vec3 look) {
        double to = -look.dot(out);
        if (to < 0.05) return null;
        Vec3 p = eye.add(look.scale(eye.subtract(at).dot(out) / to));
        double side = p.subtract(at).dot(right), up = p.y - at.y;
        return Math.abs(side) < wide / 2.0 && up > 0 && up < tall ? p : null;
    }

    int light(double x, double y) {
        Vec3 p = at.add(right.scale(x)).add(0, y, 0).add(out.scale(0.4));
        return LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(p));
    }

    // --- the frame ---

    /** Bars with a groove, corners that stand out, and a cross for a window. */
    void frame(PoseStack pose, VertexConsumer to, Vec3 eye) {
        if (border.equals("none")) return;
        boolean carved = border.equals("carved");
        pose.pushPose();
        Vec3 p = at.subtract(eye);
        pose.translate(p.x, p.y, p.z);
        double w = wide / 2.0, t = tall;
        // outer bar, inner bar one dot lower
        for (int side = -1; side <= 1; side += 2) {
            bar(pose, to, side * w - (side > 0 ? 2 : 0) * DOT, 0, side * w + (side < 0 ? 2 : 0) * DOT, t, 2);
            bar(pose, to, side * w - (side > 0 ? 3 : -2) * DOT, 0, side * w - (side > 0 ? 2 : -3) * DOT, t, 1);
        }
        for (int up = 0; up <= 1; up++) {
            double y = up * t, s = up == 0 ? 1 : -1;
            bar(pose, to, -w, Math.min(y, y + s * 2 * DOT), w, Math.max(y, y + s * 2 * DOT), 2);
            bar(
                    pose,
                    to,
                    -w,
                    Math.min(y + s * 2 * DOT, y + s * 3 * DOT),
                    w,
                    Math.max(y + s * 2 * DOT, y + s * 3 * DOT),
                    1);
        }
        for (int side = -1; side <= 1 && carved; side += 2)
            for (int up = 0; up <= 1; up++) {
                double x = side * w, y = up * t, sx = -side, sy = up == 0 ? 1 : -1;
                if (mirror) {
                    corner(pose, to, x, y, sx, sy, -1, 4, 3);
                    corner(pose, to, x, y, sx, sy, 0, 2, 4);
                } else corner(pose, to, x, y, sx, sy, 0, 3, 2);
            }
        if (carved && mirror) { // a little crown in the middle of the upper bar
            for (int i = 0; i < 3; i++) {
                double half = (5 - 2 * i) * DOT;
                bar(pose, to, -half, t + (i - 1) * DOT, half, t + i * DOT, 3 - (i == 2 ? 1 : 0));
            }
        } else if (carved) {
            for (int x = 1; x < wide; x++) bar(pose, to, x - w - DOT, 0, x - w + DOT, t, 1.5);
            for (int y = 1; y < tall; y++) if (tall < 3 || y == tall - 1) bar(pose, to, -w, y - DOT, w, y + DOT, 1.5);
            bar(pose, to, -w - 2 * DOT, -2 * DOT, w + 2 * DOT, 0, 4); // the sill
        }
        pose.popPose();
    }

    /** Its back, for one that stands in the open; a wall hides it. */
    void back(PoseStack pose, VertexConsumer to, Vec3 eye) {
        Vec3 p = at.subtract(eye).subtract(out.scale(OFF - 0.004));
        int light = LevelRenderer.getLightColor(
                Minecraft.getInstance().level, BlockPos.containing(middle().subtract(out.scale(0.5))));
        double[][] c = {{1, 1}, {1, 0}, {0, 0}, {0, 1}};
        for (int x = 0; x < wide; x++)
            for (int y = 0; y < tall; y++)
                for (double[] q : c) {
                    Vec3 v = p.add(right.scale(x + q[0] - wide / 2.0)).add(0, y + q[1], 0);
                    to.addVertex(pose.last(), (float) v.x, (float) v.y, (float) v.z)
                            .setColor(200, 200, 200, 255)
                            .setUv(frame.getU((float) q[1]), frame.getV((float) q[0]))
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light)
                            .setNormal(pose.last(), (float) -out.x, 0, (float) -out.z);
                }
    }

    private void corner(
            PoseStack pose, VertexConsumer to, double x, double y, double sx, double sy, int a, int b, double thick) {
        double x0 = x + sx * a * DOT, x1 = x + sx * b * DOT, y0 = y + sy * a * DOT, y1 = y + sy * b * DOT;
        bar(pose, to, Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1), thick);
    }

    /** A box on the wall; {@code thick} in dots. */
    private void bar(PoseStack pose, VertexConsumer to, double x0, double y0, double x1, double y1, double thick) {
        double z1 = thick * DOT, z0 = -OFF;
        double[][] faces = {
            {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1},
            {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0},
            {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0},
            {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0},
            {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0},
        };
        for (double[] f : faces) {
            // each block of its length has the picture of the block anew
            boolean upright = y1 - y0 > x1 - x0;
            double long_ = upright ? y1 - y0 : x1 - x0;
            int parts = f[14] == 1 || (upright ? f[12] != 0 : f[13] != 0) ? Math.max(1, (int) Math.ceil(long_)) : 1;
            for (int i = 0; i < parts; i++) part(pose, to, f, upright, i / long_, Math.min(1, (i + 1) / long_), parts);
        }
    }

    private void part(PoseStack pose, VertexConsumer to, double[] f, boolean upright, double a, double b, int parts) {
        double[][] p = new double[4][];
        for (int i = 0; i < 4; i++) p[i] = new double[] {f[i * 3], f[i * 3 + 1], f[i * 3 + 2]};
        if (parts > 1) {
            int k = upright ? 1 : 0;
            double low = Math.min(p[0][k], Math.min(p[1][k], p[2][k])),
                    high = Math.max(p[0][k], Math.max(p[1][k], p[2][k]));
            for (double[] q : p) q[k] = low + (high - low) * (q[k] == low ? a : b);
        }
        double shade = f[13] > 0
                ? 1.06
                : f[13] < 0 ? 0.6 : f[12] != 0 ? 0.76 : f[2] > 2.5 * DOT ? 1.04 : f[2] > 1.2 * DOT ? 0.94 : 0.78;
        int c = (int) Math.min(255, 240 * shade);
        double u0 = p[0][0], v0 = p[0][1];
        for (double[] q : p) {
            Vec3 v = right.scale(q[0]).add(0, q[1], 0).add(out.scale(q[2]));
            Vec3 n = right.scale(f[12]).add(0, f[13], 0).add(out.scale(f[14]));
            // the picture goes on by dots, so nothing is stretched
            double u = f[12] != 0 ? q[2] - f[2] : q[0] - u0, w = f[13] != 0 ? q[2] - f[2] : v0 - q[1];
            u = Math.abs(u);
            w = Math.abs(w);
            // wood goes along the bar
            double s = upright ? w : u, r = upright ? u : w;
            to.addVertex(pose.last(), (float) v.x, (float) v.y, (float) v.z)
                    .setColor(c, c, c, 255)
                    .setUv(frame.getU((float) fit(s)), frame.getV((float) fit(r)))
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light(
                            Math.clamp(q[0], -wide / 2.0 + 0.1, wide / 2.0 - 0.1), Math.clamp(q[1], 0.1, tall - 0.1)))
                    .setNormal(pose.last(), (float) n.x, (float) n.y, (float) n.z);
        }
    }

    private static double fit(double x) {
        return Math.clamp(x, 0, 1);
    }
}
