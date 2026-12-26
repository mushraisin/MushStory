package dev.mce.client.anim;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.data.model.FaceDef.Box;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * The face of a skin as it is drawn, in its own pixels (D57): the inner layer and the outer one over it.
 *
 * @param fine how many pixels of this skin are in one pixel of the usual 8x8 face
 * @param solid the outer layer has no hole at all: an old skin that does not use it
 */
record FacePixels(int fine, int[][] inner, int[][] outer, boolean solid) {
    static FacePixels of(int fine, int[][] inner, int[][] outer) {
        boolean solid = true; // old skins without an outer layer fill it with one colour
        for (int[] line : outer) for (int c : line) solid &= covers(c);
        return new FacePixels(fine, inner, outer, solid);
    }

    /** Reads the texture back from the graphics card, which works for downloaded skins too. */
    static Optional<FacePixels> read(ResourceLocation skin) {
        Minecraft.getInstance().getTextureManager().getTexture(skin).bind();
        int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        int fine = w / 64;
        if (fine < 1 || h < 16 * fine) return Optional.empty();
        try (NativeImage image = new NativeImage(w, h, false)) {
            image.downloadTexture(0, false);
            int size = 8 * fine;
            int[][] inner = new int[size][size], outer = new int[size][size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    inner[y][x] = image.getPixelRGBA(size + x, size + y);
                    outer[y][x] = image.getPixelRGBA(5 * size + x, size + y);
                }
            }
            return Optional.of(of(fine, inner, outer));
        }
    }

    int size() {
        return 8 * fine;
    }

    /** Whether the outer layer covers this pixel. */
    boolean covered(int x, int y) {
        return !solid && covers(outer[y][x]);
    }

    int at(int x, int y) {
        return covered(x, y) ? outer[y][x] : inner[y][x];
    }

    /** Whether the outer layer covers the middle of a part, so that it has to be drawn there. */
    boolean covered(Box b) {
        return covered(clamp((b.x() + b.width() / 2) * fine), clamp((b.y() + b.height() / 2) * fine));
    }

    /** The face in 8x8 pixels, whatever the skin is drawn in. */
    int[][] rough() {
        int[][] out = new int[8][8];
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++) out[y][x] = at(x * fine + fine / 2, y * fine + fine / 2);
        return out;
    }

    /** One pixel to take a colour from, in the pixels of a 64x64 skin. */
    record Dot(float u, float v, int color) {}

    Dot dot(int x, int y) {
        float left = covered(x, y) ? 40 : 8;
        return new Dot(left + (x + 0.5f) / fine, 8 + (y + 0.5f) / fine, at(x, y));
    }

    /** Pixels inside a part. */
    List<int[]> inside(Box b) {
        List<int[]> out = new ArrayList<>();
        for (int y = Math.round(b.y() * fine); y < Math.round(b.bottom() * fine); y++)
            for (int x = Math.round(b.x() * fine); x < Math.round(b.right() * fine); x++) out.add(new int[] {x, y});
        return out;
    }

    /** The colour of the skin around a part: the pixel beside it that is most like the others. */
    Dot around(Box b, boolean above, boolean below) {
        int x0 = Math.round(b.x() * fine) - 1, x1 = Math.round(b.right() * fine);
        int y0 = Math.round(b.y() * fine) - 1, y1 = Math.round(b.bottom() * fine);
        List<int[]> ring = new ArrayList<>();
        for (int y = y0 + 1; y < y1; y++) {
            add(ring, x0, y);
            add(ring, x1, y);
        }
        for (int x = x0 + 1; x < x1; x++) {
            if (above) add(ring, x, y0);
            if (below) add(ring, x, y1);
        }
        int[] best = {clamp(b.x() * fine), clamp(b.bottom() * fine)};
        long least = Long.MAX_VALUE;
        for (int[] p : ring) {
            long sum = 0;
            for (int[] o : ring) sum += apart(at(p[0], p[1]), at(o[0], o[1]));
            if (sum < least) {
                least = sum;
                best = p;
            }
        }
        return dot(best[0], best[1]);
    }

    private void add(List<int[]> to, int x, int y) {
        if (x >= 0 && y >= 0 && x < size() && y < size()) to.add(new int[] {x, y});
    }

    private int clamp(float v) {
        return Math.max(0, Math.min(size() - 1, (int) v));
    }

    static boolean covers(int c) {
        return (c >>> 24) > 127;
    }

    static int bright(int c) {
        return (c & 255) + (c >> 8 & 255) + (c >> 16 & 255);
    }

    static int apart(int a, int b) {
        int d = 0;
        for (int s = 0; s <= 16; s += 8) d += Math.abs((a >> s & 255) - (b >> s & 255));
        return d;
    }
}
