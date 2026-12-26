package dev.mce.client.play;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

/** Builds the land of a map, the frame around it and the table below for the graphics card (D106). */
final class ChartMesh {
    /** How far the frame goes out, and how high it is. */
    static final float RIM = 4.5f, EDGE = 2.4f, TABLE = -3;

    private static final int WATER = 155, TRUNK = 0x6B4E30;

    private final BufferBuilder to;
    private final ChartLand land;
    private final List<Vec3> lamps;
    private final Vec3 from;

    private ChartMesh(BufferBuilder to, ChartLand land, List<Vec3> lamps, Vec3 from) {
        this.to = to;
        this.land = land;
        this.lamps = lamps;
        this.from = from;
    }

    /**
     * @param lamps where small lights stand
     * @param from where the wave begins in which all comes up
     */
    static VertexBuffer of(ChartLand land, String look, List<Vec3> lamps, Vec3 from) {
        try (ByteBufferBuilder memory = new ByteBufferBuilder(4 << 20)) {
            BufferBuilder b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            ChartMesh m = new ChartMesh(b, land, lamps, from);
            m.table(look.equals("paper") ? 0 : TABLE);
            switch (look) {
                case "paper" -> ChartSheet.paper(m, land);
                case "night" -> ChartSheet.night(m, land);
                default -> m.model();
            }
            VertexBuffer out = new VertexBuffer(VertexBuffer.Usage.STATIC);
            out.bind();
            out.upload(b.buildOrThrow());
            VertexBuffer.unbind();
            return out;
        }
    }

    // --- one square ---

    private void dot(float x, float y, float z, int c, int a, float u, float v, float nx, float ny, float nz) {
        double lit = 0;
        for (Vec3 l : lamps) {
            double d = (l.x - x) * (l.x - x) + (l.z - z) * (l.z - z) + (l.y + 2 - y) * (l.y + 2 - y);
            lit += 1.7 / (1 + d / 7) * Math.max(0, 1 - d / 200);
        }
        double wave = Math.min(240, Math.hypot(x - from.x, z - from.z));
        to.addVertex(x, y, z)
                .setColor(c >> 16 & 255, c >> 8 & 255, c & 255, a)
                .setUv(u, v)
                .setUv2((int) wave, (int) Math.min(200, lit * 200))
                .setNormal(nx, ny, nz);
    }

    /** Lies flat; {@code own} light: 0 none, else how strong. */
    void flat(float x0, float z0, float x1, float z1, float y, int c, int a, boolean own) {
        float n = own ? 0 : 1;
        dot(x0, y, z0, c, a, -1, -1, 0, n, 0);
        dot(x0, y, z1, c, a, -1, -1, 0, n, 0);
        dot(x1, y, z1, c, a, -1, -1, 0, n, 0);
        dot(x1, y, z0, c, a, -1, -1, 0, n, 0);
    }

    void flat(float x0, float z0, float x1, float z1, float y, int c) {
        flat(x0, z0, x1, z1, y, c, 255, false);
    }

    /** A wall from one corner to the other that looks to its right. */
    private void wall(float x0, float z0, float x1, float z1, float low, float top, int c, float nx, float nz) {
        dot(x0, top, z0, c, 255, -1, -1, nx, 0, nz);
        dot(x0, low, z0, c, 255, -1, -1, nx, 0, nz);
        dot(x1, low, z1, c, 255, -1, -1, nx, 0, nz);
        dot(x1, top, z1, c, 255, -1, -1, nx, 0, nz);
    }

    // --- the land as a small copy ---

    private void model() {
        int n = land.cells;
        floor(0, 0, n, n, -0.02f, 8, "deepslate_tiles", 0x8890A8);
        for (int z = 0; z < n; z++)
            for (int x = 0; x < n; x++) {
                if (!land.known(x, z)) continue;
                float h = land.at(x, z);
                int i = z * n + x, wet = land.wet[i];
                float over = 0; // higher ground beside it takes light away
                for (int k = 0; k < 9; k++) over += Mth.clamp(land.at(x + k % 3 - 1, z + k / 3 - 1) - h, 0, 2.5f);
                float by = (1.02f + 0.05f * ChartLand.noise(x, z)) * (1 - Math.min(0.42f, over * 0.045f));
                if (wet > 0) by *= 1.12f - Math.min(0.5f, wet * 0.035f);
                if (land.tree(x, z)) {
                    tree(x, z, h);
                    by *= 0.6f;
                }
                int c = ChartLand.shade(land.color[i], by);
                flat(x, z, x + 1, z + 1, h, c, wet > 0 ? WATER : 255, false);
                side(x, z, x + 1, z, h, land.at(x, z - 1), c, wet, 0, -1);
                side(x + 1, z + 1, x, z + 1, h, land.at(x, z + 1), c, wet, 0, 1);
                side(x, z + 1, x, z, h, land.at(x - 1, z), c, wet, -1, 0);
                side(x + 1, z, x + 1, z + 1, h, land.at(x + 1, z), c, wet, 1, 0);
            }
        frame("spruce_planks", 0xE8D8C8);
    }

    /** A crown on a trunk; the crown keeps a little over the ground. */
    private void tree(int x, int z, float ground) {
        int i = z * land.cells + x;
        float all = land.crown[i], top = ground + all, low = ground + Math.min(all * 0.45f, 2.6f);
        int c = ChartLand.shade(
                land.leaf[i], 1 + 0.12f * ChartLand.noise(z, x) + 0.06f * ChartLand.noise(x / 3, z / 3));
        flat(x, z, x + 1, z + 1, top, c);
        leaves(x, z, x + 1, z, top, low, x, z - 1, c, 0, -1);
        leaves(x + 1, z + 1, x, z + 1, top, low, x, z + 1, c, 0, 1);
        leaves(x, z + 1, x, z, top, low, x - 1, z, c, -1, 0);
        leaves(x + 1, z, x + 1, z + 1, top, low, x + 1, z, c, 1, 0);
        boolean inner = land.tree(x - 1, z) && land.tree(x + 1, z) && land.tree(x, z - 1) && land.tree(x, z + 1);
        if (!inner || Math.floorMod(x + z * 2, 4) != 0) return;
        float a = x + 0.1f, b = z + 0.1f, e = x + 0.9f, f = z + 0.9f;
        wall(e, b, a, b, ground, low, TRUNK, 0, -1);
        wall(a, f, e, f, ground, low, TRUNK, 0, 1);
        wall(a, b, a, f, ground, low, TRUNK, -1, 0);
        wall(e, f, e, b, ground, low, TRUNK, 1, 0);
    }

    private void leaves(
            float x0, float z0, float x1, float z1, float top, float low, int bx, int bz, int c, int nx, int nz) {
        float from = land.tree(bx, bz) ? Math.max(low, land.top(bx, bz)) : low;
        if (from < top) wall(x1, z1, x0, z0, from, top, ChartLand.shade(c, 0.84f), nx, nz);
    }

    private void side(float x0, float z0, float x1, float z1, float h, float low, int c, int wet, int nx, int nz) {
        if (low >= h) return;
        float turf = wet != 0 ? h - low : Math.min(h - low, 1.1f);
        wall(x1, z1, x0, z0, h - turf, h, ChartLand.shade(c, 0.88f), nx, nz);
        if (turf >= h - low) return;
        float mid = Math.max(low, h - 3);
        wall(x1, z1, x0, z0, mid, h - turf, ChartLand.below(1), nx, nz);
        if (mid > low) wall(x1, z1, x0, z0, low, mid, ChartLand.below(3), nx, nz);
    }

    // --- wood around and below ---

    void frame(String block, int tint) {
        float n = land.cells, r = RIM, top = EDGE;
        beam(-r, -r, n + r, 0, top, block, tint);
        beam(-r, n, n + r, n + r, top, block, tint);
        beam(-r, 0, 0, n, top, block, tint);
        beam(n, 0, n + r, n, top, block, tint);
        for (int i = 0; i < 4; i++) { // iron at the corners
            float x = i % 2 == 0 ? -r - 0.4f : n - 0.6f, z = i / 2 == 0 ? -r - 0.4f : n - 0.6f;
            beam(x, z, x + r + 1, z + r + 1, top + 0.5f, "copper_block", 0xD8D0D0);
        }
    }

    private void beam(float x0, float z0, float x1, float z1, float top, String block, int tint) {
        floor(x0, z0, x1, z1, top, 8, block, tint);
        TextureAtlasSprite s = sprite(block);
        for (float x = x0; x < x1; x += 8) {
            float e = Math.min(x1, x + 8);
            board(s, x, z0, e, z0, top, tint, 0, -1);
            board(s, e, z1, x, z1, top, tint, 0, 1);
        }
        for (float z = z0; z < z1; z += 8) {
            float e = Math.min(z1, z + 8);
            board(s, x0, e, x0, z, top, tint, -1, 0);
            board(s, x1, z, x1, e, top, tint, 1, 0);
        }
    }

    private void board(TextureAtlasSprite s, float x0, float z0, float x1, float z1, float top, int c, int nx, int nz) {
        float part = (Math.abs(x1 - x0) + Math.abs(z1 - z0)) / 8, down = (top - TABLE) / 8;
        float u0 = s.getU(0), u1 = s.getU(part), v0 = s.getV(0), v1 = s.getV(down);
        dot(x1, top, z1, c, 255, u1, v0, nx, 0, nz);
        dot(x1, TABLE, z1, c, 255, u1, v1, nx, 0, nz);
        dot(x0, TABLE, z0, c, 255, u0, v1, nx, 0, nz);
        dot(x0, top, z0, c, 255, u0, v0, nx, 0, nz);
    }

    private void table(float y) {
        float n = land.cells;
        floor(-n, -n, 2 * n, 2 * n, y, 12, "spruce_planks", 0xA89890);
    }

    static TextureAtlasSprite sprite(String block) {
        return Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.withDefaultNamespace("block/" + block));
    }

    /** Tiles of a block, each {@code tile} units wide. */
    void floor(float x0, float z0, float x1, float z1, float y, float tile, String block, int tint) {
        TextureAtlasSprite s = sprite(block);
        for (float x = x0; x < x1; x += tile)
            for (float z = z0; z < z1; z += tile) {
                float ex = Math.min(x1, x + tile), ez = Math.min(z1, z + tile);
                float u0 = s.getU(0), u1 = s.getU((ex - x) / tile), v0 = s.getV(0), v1 = s.getV((ez - z) / tile);
                dot(x, y, z, tint, 255, u0, v0, 0, 1, 0);
                dot(x, y, ez, tint, 255, u0, v1, 0, 1, 0);
                dot(ex, y, ez, tint, 255, u1, v1, 0, 1, 0);
                dot(ex, y, z, tint, 255, u1, v0, 0, 1, 0);
            }
    }
}
