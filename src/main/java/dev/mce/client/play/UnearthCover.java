package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Earth over a find, in small blocks as large as a dot of an item (D273). It lies round the middle, goes off in layers
 * under the brush, and its crumbs fly.
 */
final class UnearthCover {
    static final int N = 22;
    /** A dot of a thing and a layer, in blocks; the most layers. */
    static final double DOT = 0.1, LAYER = 0.055;

    private static final int DEEP = 4, CRUMBS = 260;
    /** So much of it may be left when the find is clean. */
    private static final double REST = 0.07;

    private static final class Crumb {
        double x, y, z, vx, vy, vz, age, life, size;
        int u, v;
    }

    private final float[][] deep = new float[N][N];
    private final List<Crumb> crumbs = new ArrayList<>();
    private final Random random = new Random();
    private TextureAtlasSprite sprite;
    private BlockState of;
    private double all;

    void forget() {
        of = null;
    }

    void lay(BlockState block) {
        if (block.equals(of)) return;
        of = block;
        sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(block);
        crumbs.clear();
        Random r = new Random(block.hashCode());
        double[] bumps = r.doubles(12, 0, 6.28).toArray();
        all = 0;
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++) {
                double dx = x - (N - 1) / 2.0, dy = y - (N - 1) / 2.0, far = Math.hypot(dx, dy), a = Math.atan2(dy, dx);
                double edge = 10 + 0.8 * Math.sin(3 * a + bumps[0]) + 0.6 * Math.sin(5 * a + bumps[1]); // no circle
                double hills = 0.7 * Math.sin(x * 0.7 + bumps[2]) * Math.sin(y * 0.6 + bumps[3]) + 0.5 * Math.sin(x * 1.3 + y * 0.9 + bumps[4]);
                double d = far > edge ? 0 : Math.min(DEEP, 1.2 + (edge - far) * 0.36 + hills);
                deep[y][x] = (float) Math.max(far < 8 ? 1 : 0, d);
                all += deep[y][x];
            }
    }

    void clear() {
        for (float[] row : deep) java.util.Arrays.fill(row, 0);
    }

    /** 0 to 1. */
    double left() {
        double now = 0;
        for (float[] row : deep) for (float d : row) now += d;
        return all == 0 ? 0 : now / all;
    }

    boolean clean() {
        return left() < REST;
    }

    /** Nothing lies over this place of the find, 0 to 1 from its left and upper corner. */
    boolean seen(double atX, double atY) {
        int x = (int) Math.round(atX * 16 + (N - 16) / 2.0 - 0.5), y = (int) Math.round(atY * 16 + (N - 16) / 2.0 - 0.5);
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++) if (high(x + dx, y + dy) > 0) return false;
        return true;
    }

    private int high(int x, int y) {
        return x < 0 || y < 0 || x >= N || y >= N ? 0 : Mth.ceil(deep[y][x]);
    }

    /** How high it lies there. @param x, z blocks from the middle of the find */
    double top(double x, double z) {
        return high(cell(x), cell(z)) * LAYER;
    }

    private static int cell(double v) {
        return Mth.floor(v / DOT + N / 2.0);
    }

    /** @param much how far the brush has gone, in blocks. @return whether anything has gone off */
    boolean brush(double x, double z, double wayX, double wayZ, double much) {
        double cx = x / DOT + N / 2.0 - 0.5, cz = z / DOT + N / 2.0 - 0.5, wide = 2.6;
        boolean gone = false;
        for (int j = Math.max(0, (int) (cz - wide)); j <= Math.min(N - 1, cz + wide + 1); j++)
            for (int i = Math.max(0, (int) (cx - wide)); i <= Math.min(N - 1, cx + wide + 1); i++) {
                double near = 1 - Math.hypot(i - cx, j - cz) / wide;
                if (near <= 0 || deep[j][i] <= 0) continue;
                int was = high(i, j);
                deep[j][i] = (float) Math.max(0, deep[j][i] - much * 7 * (0.35 + near));
                if (deep[j][i] < 0.12f) deep[j][i] = 0;
                if (high(i, j) == was) continue;
                gone = true;
                for (int k = 0; k < 2; k++) crumb(i, j, was, wayX, wayZ);
            }
        return gone;
    }

    private void crumb(int i, int j, int high, double wayX, double wayZ) {
        if (crumbs.size() >= CRUMBS) return;
        Crumb c = new Crumb();
        c.x = (i + 0.5 - N / 2.0) * DOT;
        c.z = (j + 0.5 - N / 2.0) * DOT;
        c.y = high * LAYER;
        c.vx = wayX * 1.6 + (random.nextDouble() - 0.5) * 0.9;
        c.vz = wayZ * 1.6 + (random.nextDouble() - 0.5) * 0.9;
        c.vy = 0.5 + random.nextDouble() * 1.1;
        c.size = 0.025 + random.nextDouble() * 0.03;
        c.life = 0.9 + random.nextDouble() * 0.7;
        c.u = random.nextInt(15);
        c.v = random.nextInt(15);
        crumbs.add(c);
    }

    /** What is left is blown away at once. */
    void blow() {
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                if (deep[j][i] > 0) for (int k = 0; k < 2; k++) crumb(i, j, high(i, j), (i - N / 2.0) * 0.06, (j - N / 2.0) * 0.06);
                deep[j][i] = 0;
            }
    }

    void step(float dt) {
        for (Crumb c : crumbs) {
            c.age += dt;
            c.vy -= dt * 6;
            c.x += c.vx * dt;
            c.y += c.vy * dt;
            c.z += c.vz * dt;
            if (c.y > 0.01) continue;
            c.y = 0.01;
            c.vy *= -0.25;
            c.vx *= 0.6;
            c.vz *= 0.6;
        }
        crumbs.removeIf(c -> c.age > c.life);
    }

    // --- the picture ---

    /** In the space of the find: x to the right, y up, z to whoever looks. */
    void draw(PoseStack pose, MultiBufferSource to, int light) {
        if (sprite == null) return;
        VertexConsumer v = to.getBuffer(dev.mce.client.ui.Cuboids.world());
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                int h = high(i, j);
                if (h == 0) continue;
                float x0 = (float) ((i - N / 2.0) * DOT), z0 = (float) ((j - N / 2.0) * DOT), x1 = x0 + (float) DOT, z1 = z0 + (float) DOT, y = (float) (h * LAYER);
                int u = i % 16, w = j % 16, tone = tone(0.8 + 0.2 * h / DEEP);
                quad(pose, v, new float[] {x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0}, u, w, 0, 1, 0, light, tone);
                side(pose, v, x0, z1, x1, z1, high(i, j + 1), h, u, w, 0, 1, light);
                side(pose, v, x1, z0, x0, z0, high(i, j - 1), h, u, w, 0, -1, light);
                side(pose, v, x1, z1, x1, z0, high(i + 1, j), h, u, w, 1, 0, light);
                side(pose, v, x0, z0, x0, z1, high(i - 1, j), h, u, w, -1, 0, light);
            }
        for (Crumb c : crumbs) {
            float s = (float) (c.size * Math.min(1, (c.life - c.age) * 4)), x = (float) c.x, y = (float) c.y, z = (float) c.z;
            quad(pose, v, new float[] {x - s, y + s, z - s, x - s, y + s, z + s, x + s, y + s, z + s, x + s, y + s, z - s}, c.u, c.v, 0, 1, 0, light, 0xFFFFFFFF);
            quad(pose, v, new float[] {x - s, y + s, z + s, x - s, y - s, z + s, x + s, y - s, z + s, x + s, y + s, z + s}, c.u, c.v, 0, 0, 1, light, 0xFFD0D0D0);
        }
    }

    private static int tone(double k) {
        int c = Mth.clamp((int) (k * 255), 0, 255);
        return 0xFF000000 | c << 16 | c << 8 | c;
    }

    private void side(PoseStack pose, VertexConsumer v, float x0, float z0, float x1, float z1, int from, int to, int u, int w, int nx, int nz, int light) {
        if (to <= from) return;
        float y0 = (float) (from * LAYER), y1 = (float) (to * LAYER);
        quad(pose, v, new float[] {x0, y1, z0, x0, y0, z0, x1, y0, z1, x1, y1, z1}, u, w, nx, 0, nz, light, tone(0.62));
    }

    private void quad(PoseStack pose, VertexConsumer v, float[] p, int u, int w, float nx, float ny, float nz, int light, int color) {
        var m = pose.last();
        float u0 = sprite.getU(u / 16f), u1 = sprite.getU((u + 1) / 16f), v0 = sprite.getV(w / 16f), v1 = sprite.getV((w + 1) / 16f);
        for (int k = 0; k < 4; k++)
            v.addVertex(m, p[3 * k], p[3 * k + 1], p[3 * k + 2]).setColor(color).setUv(k < 2 ? u0 : u1, k == 1 || k == 2 ? v1 : v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m, nx, ny, nz);
    }
}
