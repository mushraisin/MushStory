package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * A picture with a thickness, as items in the hand have it (D163): one dot of it is one dot of a block. Things of the
 * mod that stand in the world are put together from such pictures.
 */
final class Slab {
    private static final float UP = 1, DOWN = 0.55f, FRONT = 0.9f, SIDE = 0.68f;
    private static final Map<String, Slab> FILES = new HashMap<>();

    /** An edge of the picture: from, how long, to which side it looks. */
    private record Edge(int x, int y, int n, int nx, int ny) {}

    final int wide, high;
    private final ResourceLocation file;
    private final List<Edge> edges = new ArrayList<>();

    private Slab(ResourceLocation file, NativeImage image) {
        this.file = file;
        wide = image.getWidth();
        high = image.getHeight();
        boolean[][] on = new boolean[high][wide];
        for (int y = 0; y < high; y++) for (int x = 0; x < wide; x++) on[y][x] = image.getPixelRGBA(x, y) >>> 24 > 25;
        for (int s = -1; s <= 1; s += 2) {
            for (int y = 0; y < high; y++)
                for (int x = 0, from = -1; x <= wide; x++) {
                    boolean edge = x < wide && on[y][x] && !(y + s >= 0 && y + s < high && on[y + s][x]);
                    if (edge && from < 0) from = x;
                    if (edge || from < 0) continue;
                    edges.add(new Edge(from, y, x - from, 0, s));
                    from = -1;
                }
            for (int x = 0; x < wide; x++)
                for (int y = 0, from = -1; y <= high; y++) {
                    boolean edge = y < high && on[y][x] && !(x + s >= 0 && x + s < wide && on[y][x + s]);
                    if (edge && from < 0) from = y;
                    if (edge || from < 0) continue;
                    edges.add(new Edge(x, from, y - from, s, 0));
                    from = -1;
                }
        }
    }

    /** @param name under {@code textures/play/} */
    static Slab of(String name) {
        return FILES.computeIfAbsent(name, n -> {
            var file = ResourceLocation.fromNamespaceAndPath("mce", "textures/play/" + n + ".png");
            try (var in = Minecraft.getInstance().getResourceManager().open(file);
                    var image = NativeImage.read(in)) {
                return new Slab(file, image);
            } catch (IOException e) { // a pack took it away
                return new Slab(file, new NativeImage(1, 1, true));
            }
        });
    }

    static void forget() {
        FILES.clear();
    }

    ResourceLocation file() {
        return file;
    }

    /** Draws it standing: {@code cx} is its middle, {@code bottom} its lower edge, {@code z} its middle in depth. */
    void draw(PoseStack pose, MultiBufferSource to, float cx, float bottom, float z, float deep, int light, int tint) {
        VertexConsumer c = to.getBuffer(RenderType.entityCutoutNoCull(file));
        float x0 = cx - wide / 2f, y1 = bottom + high, front = z + deep / 2, back = z - deep / 2;
        Pen p = new Pen(c, pose.last(), light, tint, wide, high);
        p.quad(FRONT, 0, 0, 1, new float[] {x0, y1, front, x0, bottom, front, x0 + wide, bottom, front, x0 + wide, y1, front}, 0, 0, wide, high);
        p.quad(FRONT, 0, 0, -1, new float[] {x0, y1, back, x0, bottom, back, x0 + wide, bottom, back, x0 + wide, y1, back}, 0, 0, wide, high);
        for (Edge e : edges) {
            if (e.ny != 0) {
                float y = y1 - e.y - (e.ny > 0 ? 1 : 0), a = x0 + e.x, b = a + e.n;
                p.quad(e.ny < 0 ? UP : DOWN, 0, -e.ny, 0, new float[] {a, y, back, a, y, front, b, y, front, b, y, back}, e.x, e.y, e.n, 1);
            } else {
                float x = x0 + e.x + (e.nx > 0 ? 1 : 0), a = y1 - e.y, b = a - e.n;
                p.quad(SIDE, e.nx, 0, 0, new float[] {x, a, back, x, b, back, x, b, front, x, a, front}, e.x, e.y, 1, e.n);
            }
        }
    }

    /** One light for all corners of a side. */
    record Pen(VertexConsumer to, PoseStack.Pose pose, int light, int tint, float wide, float high) {
        /** @param v four corners: upper left, lower left, lower right, upper right */
        void quad(float shade, int nx, int ny, int nz, float[] v, float u, float t, float w, float h) {
            quad(shade, nx, ny, nz, v, new float[] {u, t, u, t + h, u + w, t + h, u + w, t});
        }

        /** @param uv where in the picture each corner is, in its dots */
        void quad(float shade, int nx, int ny, int nz, float[] v, float[] uv) {
            for (int i = 0; i < 4; i++) {
                to.addVertex(pose, v[i * 3], v[i * 3 + 1], v[i * 3 + 2])
                        .setColor(
                                (int) ((tint >> 16 & 255) * shade),
                                (int) ((tint >> 8 & 255) * shade),
                                (int) ((tint & 255) * shade),
                                tint >>> 24)
                        .setUv(uv[i * 2] / wide, uv[i * 2 + 1] / high)
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(pose, nx, ny, nz);
            }
        }
    }

    /** The light of the world there, but at least so much of its own, 0 to 1. */
    static int light(int world, float own) {
        return LightTexture.pack(Math.max(LightTexture.block(world), Math.round(15 * own)), LightTexture.sky(world));
    }
}
