package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The land that stands in mist (D136): its squares, and a picture of its heights from which the shadows come. */
final class ChartMist {
    private static final ResourceLocation HEIGHTS = ResourceLocation.fromNamespaceAndPath("mce", "map_heights");
    /** Heights fill two bytes up to this. */
    private static final float MOST = 128;

    private static final int WATER = 155, MIST = 40, TRUNK = 0x5A4330, EARTH = 0x6B4C34;

    private final BufferBuilder to;
    private final ChartLand land;
    private final List<Vec3> lamps;
    private final Vec3 from;
    /** Colours belong to the place of the world, not to the part of it that is shown. */
    private final int ox, oz;

    private ChartMist(BufferBuilder to, ChartLand land, List<Vec3> lamps, Vec3 from) {
        this.to = to;
        this.land = land;
        this.lamps = lamps;
        this.from = from;
        ox = Math.floorDiv(land.x0, land.step);
        oz = Math.floorDiv(land.z0, land.step);
    }

    /** All of it, but not yet on the graphics card; it may be made beside the game. */
    record Made(ByteBufferBuilder memory, MeshData mesh, NativeImage heights, float tall) {
        VertexBuffer upload() {
            VertexBuffer out = new VertexBuffer(VertexBuffer.Usage.STATIC);
            out.bind();
            out.upload(mesh);
            VertexBuffer.unbind();
            memory.close();
            return out;
        }

        ResourceLocation picture() {
            Minecraft.getInstance().getTextureManager().register(HEIGHTS, new DynamicTexture(heights));
            return HEIGHTS;
        }

        void close() {
            mesh.close();
            memory.close();
            heights.close();
        }
    }

    static Made make(ChartLand land, List<Vec3> lamps, Vec3 from) {
        ByteBufferBuilder memory = new ByteBufferBuilder(4 << 20);
        BufferBuilder b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        new ChartMist(b, land, lamps, from).all();
        return new Made(memory, b.buildOrThrow(), heights(land), tallest(land));
    }

    // --- the picture of the heights ---

    /** Red and green: how high; blue: how far from what is not known; alpha: how open to the sky. */
    private static NativeImage heights(ChartLand l) {
        int n = l.cells;
        NativeImage out = new NativeImage(n, n, false);
        for (int z = 0; z < n; z++)
            for (int x = 0; x < n; x++) {
                float h = l.top(x, z);
                int high = Math.round(Math.min(h, MOST) / MOST * 65535);
                int far = Math.round(edge(l, x, z) * 25.5f), open = Math.round(sky(l, x, z, h) * 255);
                out.setPixelRGBA(x, z, open << 24 | far << 16 | (high & 255) << 8 | high >> 8);
            }
        return out;
    }

    private static float tallest(ChartLand l) {
        float most = 1;
        for (int z = 0; z < l.cells; z++) for (int x = 0; x < l.cells; x++) most = Math.max(most, l.top(x, z));
        return most;
    }

    /** Cells to the nearest one that is not known, up to 10; what is beside the map is not known either. */
    private static float edge(ChartLand l, int x, int z) {
        if (!l.known(x, z)) return 0;
        for (int d = 1; d < 10; d++)
            for (int i = -d; i <= d; i++)
                if (!l.known(x + i, z - d)
                        || !l.known(x + i, z + d)
                        || !l.known(x - d, z + i)
                        || !l.known(x + d, z + i)) return d;
        return 10;
    }

    private static final int[][] WAYS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

    /** What stands around takes light of the sky away. */
    private static float sky(ChartLand l, int x, int z, float h) {
        float all = 0;
        for (int[] w : WAYS) {
            float most = 0;
            for (int d = 1; d <= 7; d++) {
                float far = d * (w[0] != 0 && w[1] != 0 ? 1.41f : 1);
                most = Math.max(most, (l.top(x + w[0] * d, z + w[1] * d) - h) / far);
            }
            all += 1 - most / Mth.sqrt(1 + most * most);
        }
        return Mth.clamp(all / WAYS.length, 0.15f, 1);
    }

    // --- its squares ---

    private void dot(float x, float y, float z, int c, int a, float nx, float ny, float nz) {
        double lit = 0;
        for (Vec3 l : lamps) {
            double d = l.distanceToSqr(x, y - 1.5, z);
            lit += 1.1 / (1 + d / 6) * Math.max(0, 1 - d / 150);
        }
        double wave = Math.min(240, Math.hypot(x - from.x, z - from.z));
        to.addVertex(x, y, z)
                .setColor(c >> 16 & 255, c >> 8 & 255, c & 255, a)
                .setUv(0, 0)
                .setUv2((int) wave, (int) Math.min(200, lit * 200))
                .setNormal(nx, ny, nz);
    }

    private void flat(float x0, float z0, float x1, float z1, float y, int c, int a) {
        dot(x0, y, z0, c, a, 0, 1, 0);
        dot(x0, y, z1, c, a, 0, 1, 0);
        dot(x1, y, z1, c, a, 0, 1, 0);
        dot(x1, y, z0, c, a, 0, 1, 0);
    }

    private void wall(float x0, float z0, float x1, float z1, float low, float top, int c, int nx, int nz) {
        if (top <= low) return;
        dot(x0, top, z0, c, 255, nx, 0, nz);
        dot(x0, low, z0, c, 255, nx, 0, nz);
        dot(x1, low, z1, c, 255, nx, 0, nz);
        dot(x1, top, z1, c, 255, nx, 0, nz);
    }

    /** The four sides of a cell: where they begin and end, and to where they look. */
    private static final int[][] SIDES = {
        {1, 0, 0, 0, 0, -1}, {0, 1, 1, 1, 0, 1}, {0, 0, 0, 1, -1, 0}, {1, 1, 1, 0, 1, 0}
    };

    private void all() {
        int n = land.cells;
        flat(-5 * n, -5 * n, 6 * n, 6 * n, 0.6f, 0xFFFFFF, MIST);
        for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) if (land.known(x, z)) cell(x, z, z * n + x);
    }

    private void cell(int x, int z, int i) {
        float h = land.at(x, z);
        int wet = land.wet[i];
        int c = wet > 0 ? deep(wet) : ground(x, z, h, land.color[i]);
        flat(x, z, x + 1, z + 1, h, c, wet > 0 ? WATER : 255);
        for (int[] s : SIDES) {
            float low = land.at(x + s[4], z + s[5]), turf = wet > 0 ? h : h - 0.55f;
            if (low >= h) continue;
            float x0 = x + s[0], z0 = z + s[1], x1 = x + s[2], z1 = z + s[3];
            wall(x0, z0, x1, z1, Math.max(low, turf), h, ChartLand.shade(c, 0.92f), s[4], s[5]);
            // a low step shows earth, a cliff shows rock
            float cliff = Mth.clamp((h - low - 1.5f) / 2.5f, 0, 1);
            int under = mix(EARTH, rock(x + ox, z + oz), cliff);
            wall(x0, z0, x1, z1, low, Math.max(low, turf), under, s[4], s[5]);
        }
        if (land.tree(x, z)) tree(x, z, i, h);
    }

    private void tree(int x, int z, int i, float ground) {
        float all = land.crown[i], top = ground + all, low = ground + Math.min(all * 0.3f, 1.4f);
        float by = 0.94f + 0.05f * ChartLand.noise(z + oz, x + ox) + 0.07f * patch(x + ox, z + oz, 5);
        int c = ChartLand.shade(grade(land.leaf[i], 0.80f), by * 0.92f);
        flat(x, z, x + 1, z + 1, top, c, 255);
        for (int[] s : SIDES) {
            int bx = x + s[4], bz = z + s[5];
            float to = land.tree(bx, bz) ? Math.max(low, land.top(bx, bz)) : low;
            wall(x + s[0], z + s[1], x + s[2], z + s[3], to, top, ChartLand.shade(c, 0.9f), s[4], s[5]);
        }
        boolean inner = land.tree(x - 1, z) && land.tree(x + 1, z) && land.tree(x, z - 1) && land.tree(x, z + 1);
        if (!inner || Math.floorMod(x + ox + (z + oz) * 2, 4) != 0) return;
        for (int[] s : SIDES) wall(x + s[0], z + s[1], x + s[2], z + s[3], ground, low, TRUNK, s[4], s[5]);
    }

    // --- colours ---

    /** Large soft patches, few single dots; steep ground is bare. */
    private int ground(int x, int z, float h, int c) {
        float steep = 0;
        for (int[] w : WAYS) steep = Math.max(steep, Math.abs(land.at(x + w[0], z + w[1]) - h));
        if (!land.known(x - 1, z) || !land.known(x + 1, z) || !land.known(x, z - 1) || !land.known(x, z + 1)) steep = 0;
        int own = grade(c, 0.86f);
        own = mix(own, rock(x + ox, z + oz), Mth.clamp((steep - 2.2f) / 2, 0, 0.75f));
        return ChartLand.shade(own, 1 + 0.025f * ChartLand.noise(x + ox, z + oz) + 0.09f * patch(x + ox, z + oz, 9));
    }

    private static int rock(int x, int z) {
        return ChartLand.shade(0x7A7C86, 1 + 0.05f * ChartLand.noise(z, x) + 0.06f * patch(x, z, 6));
    }

    private static int deep(int wet) {
        return mix(0x3A78C4, 0x1B3C6C, Mth.clamp(wet / 9f, 0, 1));
    }

    /** Less bright than the game's own map. */
    private static int grade(int c, float keep) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, grey = (r * 3 + g * 5 + b * 2) / 10;
        return mix(0xFF000000 | grey << 16 | grey << 8 | Math.min(255, grey + 8), c, keep);
    }

    static int mix(int a, int b, float k) {
        int r = (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255);
        int g = (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255), l = (int) Mth.lerp(k, a & 255, b & 255);
        return 0xFF000000 | r << 16 | g << 8 | l;
    }

    /** Soft noise with spots of this size: -1 to 1. */
    private static float patch(int x, int z, int size) {
        int a = Math.floorDiv(x, size), b = Math.floorDiv(z, size);
        float u = (float) Mth.smoothstep(Math.floorMod(x, size) / (float) size);
        float v = (float) Mth.smoothstep(Math.floorMod(z, size) / (float) size);
        return Mth.lerp(
                v,
                Mth.lerp(u, ChartLand.noise(a, b), ChartLand.noise(a + 1, b)),
                Mth.lerp(u, ChartLand.noise(a, b + 1), ChartLand.noise(a + 1, b + 1)));
    }
}
