package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The blocks of a {@link Relief} for the graphics card, and its numbers as a picture for the light (D107). */
final class WallMesh {
    private static final float DEEP = 16;

    private final Relief wall;
    private final BufferBuilder to;

    private WallMesh(Relief wall, BufferBuilder to) {
        this.wall = wall;
        this.to = to;
    }

    /** Textures by the kinds of {@link Relief}. */
    static TextureAtlasSprite[] sprites(String block, String letters, String frame) {
        BlockState plain = state(block, Blocks.DEEPSLATE_TILES.defaultBlockState());
        TextureAtlasSprite[] all = {
            sprite(plain), sprite(old(block, plain)), sprite(state(letters, plain)), sprite(state(frame, plain)), null
        };
        return all;
    }

    /** The columns from {@code x0} up to {@code x1}; null when they are empty. */
    static VertexBuffer of(Relief wall, TextureAtlasSprite[] all, int x0, int x1) {
        try (ByteBufferBuilder memory = new ByteBufferBuilder(2 << 20)) {
            var b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            var m = new WallMesh(wall, b);
            for (int y = 0; y < wall.tall; y++) for (int x = x0; x < Math.min(x1, wall.wide); x++) m.block(x, y, all);
            var made = b.build();
            if (made == null) return null; // there is nothing here
            VertexBuffer out = new VertexBuffer(VertexBuffer.Usage.STATIC);
            out.bind();
            out.upload(made);
            VertexBuffer.unbind();
            return out;
        }
    }

    static BlockState state(String id, BlockState other) {
        ResourceLocation at = ResourceLocation.tryParse(id);
        return at == null || !BuiltInRegistries.BLOCK.containsKey(at)
                ? other
                : BuiltInRegistries.BLOCK.get(at).defaultBlockState();
    }

    /** Some blocks have a cracked or a mossy brother; a few of those make a wall look old. */
    private static BlockState old(String id, BlockState plain) {
        ResourceLocation at = ResourceLocation.tryParse(id);
        if (at != null)
            for (String how : List.of("cracked_", "mossy_")) {
                BlockState s = state(at.withPrefix(how).toString(), plain);
                if (s != plain) return s;
            }
        return plain;
    }

    static TextureAtlasSprite sprite(BlockState s) {
        Minecraft mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(s);
        var quads = model.getQuads(s, Direction.SOUTH, RandomSource.create(4));
        return quads.isEmpty()
                ? mc.getBlockRenderer().getBlockModelShaper().getTexture(s, mc.level, BlockPos.ZERO)
                : quads.get(0).getSprite();
    }

    private void block(int x, int y, TextureAtlasSprite[] all) {
        int i = wall.at(x, y);
        TextureAtlasSprite s = all[wall.kind[i]];
        if (s == null) return;
        float z = wall.out[i];
        int when = (int) Math.min(Relief.NEVER, wall.when[i]), a = wall.kind[i] == Relief.LETTER ? 128 : 255;
        int c = 255 - (int) (Relief.noise(x + 7, y * 3) * 26);
        float[] front = {x, y + 1, z, x, y, z, x + 1, y, z, x + 1, y + 1, z};
        quad(s, front, 0, 0, 1, 1, c, a, when, 0, 0, 1);
        side(s, x, y, x, y + 1, z, wall.out(x - 1, y), c, a, when, -1, 0);
        side(s, x + 1, y + 1, x + 1, y, z, wall.out(x + 1, y), c, a, when, 1, 0);
        side(s, x + 1, y, x, y, z, wall.out(x, y - 1), c, a, when, 0, -1);
        side(s, x, y + 1, x + 1, y + 1, z, wall.out(x, y + 1), c, a, when, 0, 1);
    }

    /** From the front of a block back to the one beside it. */
    private void side(
            TextureAtlasSprite s,
            int x0,
            int y0,
            int x1,
            int y1,
            float z,
            float by,
            int c,
            int a,
            int when,
            int nx,
            int ny) {
        for (float from = z; from > Math.max(by, z - DEEP) + 0.001f; from -= 1) {
            float low = Math.max(from - 1, by);
            float[] p = {x0, y0, low, x0, y0, from, x1, y1, from, x1, y1, low};
            // the grain of the block goes on round its edge
            quad(s, p, 0, 0, from - low, 1, c, a, when, nx, ny, 0);
        }
    }

    private void quad(
            TextureAtlasSprite s,
            float[] p,
            float u0,
            float v0,
            float u1,
            float v1,
            int c,
            int a,
            int when,
            int nx,
            int ny,
            int nz) {
        float[] u = nz == 1 ? new float[] {u0, u0, u1, u1} : new float[] {u1, u0, u0, u1};
        float[] v = nz == 1 ? new float[] {v0, v1, v1, v0} : new float[] {v0, v0, v1, v1};
        for (int i = 0; i < 4; i++)
            to.addVertex(p[i * 3], p[i * 3 + 1], p[i * 3 + 2])
                    .setColor(c, c, c, a)
                    .setUv(s.getU(u[i]), s.getV(v[i]))
                    .setUv2(when, 0)
                    .setNormal(nx, ny, nz);
    }

    /** How far each block stands out, how near it is to letters and when those begin to shine. */
    static DynamicTexture numbers(Relief r, int reach) {
        NativeImage out = new NativeImage(r.wide, r.tall, false);
        float[] near = new float[r.out.length], when = new float[r.out.length];
        for (int y = 0; y < r.tall; y++)
            for (int x = 0; x < r.wide; x++) {
                if (r.kind[r.at(x, y)] != Relief.LETTER) continue;
                for (int j = -reach; j <= reach; j++)
                    for (int i = -reach; i <= reach; i++) {
                        if (!r.in(x + i, y + j)) continue;
                        double d = Math.hypot(i, j) / reach;
                        if (d >= 1) continue;
                        float much = (float) ((1 - d) * (1 - d) * 0.04);
                        near[r.at(x + i, y + j)] += much;
                        when[r.at(x + i, y + j)] += much * r.when[r.at(x, y)];
                    }
            }
        for (int i = 0; i < near.length; i++) {
            int h = Math.clamp(Math.round((r.out[i] + 4) * 8), 0, 255);
            int g = (int) (Math.min(1, near[i]) * 255),
                    t = near[i] > 0 ? (int) Math.min(Relief.NEVER, when[i] / near[i]) : Relief.NEVER;
            out.setPixelRGBA(i % r.wide, i / r.wide, (t >> 8) << 24 | (t & 255) << 16 | g << 8 | h);
        }
        return new DynamicTexture(out);
    }
}
