package dev.mce.client.look;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** A picture of any usual kind (png, jpg, bmp) on the graphics card; the frames of a film go into the same one. */
public final class Raster extends AbstractTexture {
    /** Pixels in memory; {@link #free} them. */
    public record Pixels(ByteBuffer rgba, int width, int height) {
        public void free() {
            STBImage.stbi_image_free(rgba);
        }
    }

    private int width, height;

    /** @param file a direct buffer or bytes; any thread */
    public static Pixels decode(byte[] file, int length) throws IOException {
        ByteBuffer in = MemoryUtil.memAlloc(length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            in.put(file, 0, length).flip();
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), n = stack.mallocInt(1);
            ByteBuffer out = STBImage.stbi_load_from_memory(in, w, h, n, 4);
            if (out == null) throw new IOException("not a picture: " + STBImage.stbi_failure_reason());
            return new Pixels(out, w.get(0), h.get(0));
        } finally {
            MemoryUtil.memFree(in);
        }
    }

    /** Any picture as one of the game; {@code close} it. */
    public static NativeImage image(byte[] file) throws IOException {
        Pixels p = decode(file, file.length);
        try {
            NativeImage out = new NativeImage(p.width, p.height, false);
            for (int i = 0; i < p.width * p.height; i++) {
                int at = i * 4, c = p.rgba.get(at) & 255 | (p.rgba.get(at + 1) & 255) << 8;
                out.setPixelRGBA(i % p.width, i / p.width, c | (p.rgba.get(at + 2) & 255) << 16 | p.rgba.get(at + 3) << 24);
            }
            return out;
        } finally {
            p.free();
        }
    }

    public void upload(Pixels p, boolean smooth) {
        if (p.width != width || p.height != height) {
            TextureUtil.prepareImage(getId(), p.width, p.height);
            width = p.width;
            height = p.height;
        }
        setFilter(smooth, false);
        bind();
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GlStateManager._texSubImage2D(
                GL11.GL_TEXTURE_2D,
                0,
                0,
                0,
                width,
                height,
                GL11.GL_RGBA,
                GL11.GL_UNSIGNED_BYTE,
                MemoryUtil.memAddress(p.rgba));
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    @Override
    public void load(ResourceManager resources) {
        // it is filled by upload
    }
}
