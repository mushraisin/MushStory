package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Consumer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * A {@link WingArt} as a body: panes with metal that stands out on both sides, a little bent (D141). It is counted in dots
 * from where the wing begins: x along it, y up, z to the one who looks.
 */
final class WingMesh implements AutoCloseable {
    /** How the shader of the glass knows what it draws: the alpha of a corner. */
    static final int METAL = 255, GLASS = 128;

    private static final float[] THICK = {0, 0.3f, 1.1f, 1.5f, 2.1f};
    private static final float BEND = 9;

    final WingArt art;
    private final VertexBuffer mesh;
    private final NativeImage image, stain;
    private final DynamicTexture texture, through;

    WingMesh(WingArt art) {
        this.art = art;
        mesh = made(this::build);
        image = new NativeImage(art.w, art.h, true);
        stain = new NativeImage(art.w, art.h, true);
        texture = new DynamicTexture(image);
        through = new DynamicTexture(stain);
        through.setFilter(true, false);
    }

    /** How far the wing is bent to the viewer at this dot. */
    static float bend(float x, float w) {
        float k = Mth.clamp(x / w, 0, 1);
        return BEND * k * k;
    }

    static VertexBuffer made(Consumer<BufferBuilder> how) {
        try (ByteBufferBuilder memory = new ByteBufferBuilder(1 << 20)) {
            var b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            how.accept(b);
            VertexBuffer out = new VertexBuffer(VertexBuffer.Usage.STATIC);
            out.bind();
            out.upload(b.buildOrThrow());
            VertexBuffer.unbind();
            return out;
        }
    }

    // --- its shape ---

    private int kind(int x, int y) {
        return x < 0 || y < 0 || x >= art.w || y >= art.h ? WingArt.NONE : art.kind[y * art.w + x];
    }

    private void build(BufferBuilder b) {
        for (int y = 0; y < art.h; y++)
            for (int x = 0, to; x < art.w; x = to) {
                int k = kind(x, y), c = art.glass.here(x, y);
                for (to = x + 1; to < art.w && to < x + 8 && kind(to, y) == k && art.glass.here(to, y) == c; ) to++;
                if (k == WingArt.NONE) continue;
                // each pane is set in a little askew, so they do not all shine at once
                int lean = k == WingArt.PANE ? Mth.murmurHash3Mixer(c * 31 + 7) : 0x8080;
                int tone = (k == WingArt.PANE ? GLASS : METAL) << 24 | lean & 0xFFFF;
                float t = THICK[k];
                face(b, x, to, y, t, 1, tone);
                face(b, x, to, y, -t, -1, tone);
                if (k == WingArt.PANE) continue;
                for (int i = x; i < to; i++) {
                    side(b, i, y, t, i, y + 1, i, y, -1, 0, THICK[kind(i - 1, y)], tone);
                    side(b, i, y, t, i + 1, y, i + 1, y + 1, 1, 0, THICK[kind(i + 1, y)], tone);
                    side(b, i, y, t, i, y, i + 1, y, 0, 1, THICK[kind(i, y - 1)], tone);
                    side(b, i, y, t, i + 1, y + 1, i, y + 1, 0, -1, THICK[kind(i, y + 1)], tone);
                }
            }
    }

    private void face(BufferBuilder b, int x0, int x1, int y, float z, int way, int tone) {
        int a = way > 0 ? x0 : x1, c = way > 0 ? x1 : x0;
        corner(b, a, y, z, a, y, 0, 0, way, tone);
        corner(b, a, y + 1, z, a, y + 1, 0, 0, way, tone);
        corner(b, c, y + 1, z, c, y + 1, 0, 0, way, tone);
        corner(b, c, y, z, c, y, 0, 0, way, tone);
    }

    /** Metal beside something lower, before and behind it. */
    private void side(
            BufferBuilder b, int x, int y, float t, int x0, int y0, int x1, int y1, int nx, int ny, float low, int tone) {
        if (low >= t) return;
        for (int s = -1; s <= 1; s += 2) {
            float near = s > 0 ? t : -low, far = s > 0 ? low : -t;
            float u = x + 0.5f, v = y + 0.5f;
            corner(b, x0, y0, near, u, v, nx, ny, 0, tone);
            corner(b, x0, y0, far, u, v, nx, ny, 0, tone);
            corner(b, x1, y1, far, u, v, nx, ny, 0, tone);
            corner(b, x1, y1, near, u, v, nx, ny, 0, tone);
        }
    }

    private void corner(BufferBuilder b, float x, float y, float z, float u, float v, int nx, int ny, int nz, int tone) {
        float from = x - art.glass.ox;
        b.addVertex(from, art.glass.oy - y, z + bend(from, art.w))
                .setColor(tone)
                .setUv(u / art.w, v / art.h)
                .setUv2(0, 0)
                .setNormal(nx, ny, nz);
    }

    // --- its picture ---

    /** Is called when something in the wing has changed. */
    boolean paint() {
        boolean goes = art.paint();
        for (int y = 0; y < art.h; y++)
            for (int x = 0; x < art.w; x++) {
                int i = y * art.w + x;
                image.setPixelRGBA(x, y, abgr(art.art[i]));
                stain.setPixelRGBA(x, y, abgr(art.light[i]));
            }
        texture.upload();
        through.upload();
        return goes;
    }

    private static int abgr(int argb) {
        return argb & 0xFF00FF00 | (argb & 255) << 16 | argb >> 16 & 255;
    }

    int stain() {
        return through.getId();
    }

    void draw(Matrix4f see, Matrix4f projection, ShaderInstance shader) {
        RenderSystem.setShaderTexture(0, texture.getId());
        mesh.bind();
        mesh.drawWithShader(see, projection, shader);
        VertexBuffer.unbind();
    }

    @Override
    public void close() {
        mesh.close();
        texture.close();
        through.close();
    }
}
