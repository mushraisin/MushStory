package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A thing put together of boxes of any size, whose dots stay as large as those of a block; it is made once and drawn many
 * times.
 */
final class Smith {
    private record Corner(Vector3f at, float u, float v, Vector3f way) {}

    private final List<Corner> all = new ArrayList<>();

    static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance()
                .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(ResourceLocation.fromNamespaceAndPath("mce", "block/" + name));
    }

    Smith box(TextureAtlasSprite of, double x, double y, double z, double w, double h, double d) {
        return box(of, new Matrix4f().translation((float) x, (float) y, (float) z), w, h, d);
    }

    /** @param at where its middle is and how it is turned */
    Smith box(TextureAtlasSprite of, Matrix4f at, double w, double h, double d) {
        for (int s = -1; s <= 1; s += 2) {
            side(of, at, new Vector3f(0, 0, s), new Vector3f(s, 0, 0), new Vector3f(0, 1, 0), w, h, d);
            side(of, at, new Vector3f(s, 0, 0), new Vector3f(0, 0, -s), new Vector3f(0, 1, 0), d, h, w);
            side(of, at, new Vector3f(0, s, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, -s), w, d, h);
        }
        return this;
    }

    /** One side out of pieces no larger than the picture. */
    private void side(TextureAtlasSprite of, Matrix4f at, Vector3f out, Vector3f right, Vector3f up, double w, double h, double deep) {
        for (double a = 0; a < w - 1e-4; a++)
            for (double b = 0; b < h - 1e-4; b++) {
                double a1 = Math.min(w, a + 1), b1 = Math.min(h, b + 1);
                quad(of, at, out, right, up, a - w / 2, h / 2 - b, a1 - w / 2, h / 2 - b1, deep / 2, (float) (a1 - a), (float) (b1 - b));
            }
    }

    /**
     * Something round and long, along y: the light painted in its picture goes with it.
     *
     * @param u0 the first of the columns it has there, 0 to 1
     */
    Smith bar(TextureAtlasSprite of, Matrix4f at, double thick, double length, float u0, float u1) {
        Vector3f up = new Vector3f(0, 1, 0);
        double r = thick / 2, l = length / 2;
        for (int s = -1; s <= 1; s += 2) {
            quad(of, at, new Vector3f(0, 0, s), new Vector3f(s, 0, 0), up, -r, l, r, -l, r, u0, 0, u1, (float) Math.min(1, length));
            quad(of, at, new Vector3f(s, 0, 0), new Vector3f(0, 0, -s), up, -r, l, r, -l, r, u0, 0, u1, (float) Math.min(1, length));
            quad(of, at, new Vector3f(0, s, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, -s), -r, r, r, -r, l, u0, 0, u1, u1 - u0);
        }
        return this;
    }

    /** The left upper part of a picture, as much as {@code u} and {@code v}, on the side of something towards {@code turn}. */
    Smith plate(TextureAtlasSprite of, float turn, double z, double w, double h, float u, float v) {
        return plate(of, new Matrix4f().rotateY(turn), z, w, h, u, v);
    }

    /** @param turn turns +z to where it looks */
    Smith plate(TextureAtlasSprite of, Matrix4f turn, double z, double w, double h, float u, float v) {
        quad(of, turn, new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), -w / 2, h / 2, w / 2, -h / 2, z, 0, 0, u, v);
        return this;
    }

    private void quad(TextureAtlasSprite of, Matrix4f at, Vector3f out, Vector3f right, Vector3f up, double x0, double y0, double x1, double y1, double deep, float u, float v) {
        quad(of, at, out, right, up, x0, y0, x1, y1, deep, 0, 0, u, v);
    }

    private void quad(TextureAtlasSprite of, Matrix4f at, Vector3f out, Vector3f right, Vector3f up, double x0, double y0, double x1, double y1, double deep, float u0, float v0, float u, float v) {
        Vector3f way = at.transformDirection(new Vector3f(out)).normalize();
        double[][] q = {{x0, y0, u0, v0}, {x0, y1, u0, v}, {x1, y1, u, v}, {x1, y0, u, v0}};
        for (double[] c : q) {
            Vector3f p = new Vector3f(out).mul((float) deep).fma((float) c[0], right).fma((float) c[1], up);
            all.add(new Corner(at.transformPosition(p), of.getU((float) c[2]), of.getV((float) c[3]), way));
        }
    }

    void draw(PoseStack.Pose pose, VertexConsumer to, int light) {
        for (Corner c : all)
            to.addVertex(pose, c.at.x, c.at.y, c.at.z)
                    .setColor(-1)
                    .setUv(c.u, c.v)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, c.way.x, c.way.y, c.way.z);
    }

    /** A turn that brings up to {@code way}, and then round it. */
    static Matrix4f along(Vec3 way, float round) {
        return new Matrix4f()
                .rotate(new org.joml.Quaternionf().rotationTo(new Vector3f(0, 1, 0), way.toVector3f().normalize()))
                .rotateY(round);
    }
}
