package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;

/** A wall as numbers: how far each of its blocks stands out and what it is made of (D107). Row 0 is the lowest. */
final class Relief {
    static final byte WALL = 0, OLD = 1, LETTER = 2, FRAME = 3, NOTHING = 4;
    static final int NEVER = 32000;

    /** What stands out as far as this is ground; it throws no shadows. */
    static final float FLOOR = 8;

    final int wide, tall;
    final float[] out;
    final byte[] kind;
    /** When a letter begins to give light, in ticks. */
    final float[] when;

    Relief(int wide, int tall) {
        this.wide = wide;
        this.tall = tall;
        out = new float[wide * tall];
        kind = new byte[wide * tall];
        when = new float[wide * tall];
        for (int i = 0; i < out.length; i++) { // a wall is never quite even
            double n = noise(i % wide, i / wide), m = noise(i / wide + 91, i % wide);
            out[i] = n > 0.93 ? 0.25f : n < 0.05 ? -0.25f : 0;
            kind[i] = m > 0.86 ? OLD : WALL;
        }
        Arrays.fill(when, NEVER);
    }

    static double noise(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65536.0;
    }

    boolean in(int x, int y) {
        return x >= 0 && y >= 0 && x < wide && y < tall;
    }

    int at(int x, int y) {
        return y * wide + x;
    }

    /** How far the block stands out; nothing is around the wall. */
    float out(int x, int y) {
        return in(x, y) ? out[at(x, y)] : -3;
    }

    float top() {
        float t = 0;
        for (float o : out) if (o < FLOOR) t = Math.max(t, o);
        return t;
    }

    /** The pixels of a word as the font of the game draws it: rows from above, true where there is ink. */
    static boolean[][] word(String s) {
        Minecraft mc = Minecraft.getInstance();
        int w = Math.max(1, mc.font.width(s)), h = 12;
        var to = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        to.setClearColor(0, 0, 0, 0);
        to.clear(Minecraft.ON_OSX);
        to.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, -100, 100), VertexSorting.ORTHOGRAPHIC_Z);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        var buffer = mc.renderBuffers().bufferSource();
        mc.font.drawInBatch(
                s, 0, 2, -1, false, new Matrix4f(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        buffer.endBatch();
        boolean[][] ink = new boolean[h][w];
        try (NativeImage image = new NativeImage(w, h, false)) {
            RenderSystem.bindTexture(to.getColorTextureId());
            image.downloadTexture(0, false);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) ink[y][x] = (image.getPixelRGBA(x, h - 1 - y) >>> 24) > 100;
        }
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        to.destroyBuffers();
        mc.getMainRenderTarget().bindWrite(true);
        return ink;
    }

    /** @param left the first column of the word, @param top its highest row; @param by how far it stands out */
    void put(boolean[][] word, int left, int top, float by) {
        for (int y = 0; y < word.length; y++)
            for (int x = 0; x < word[y].length; x++) {
                if (!word[y][x] || !in(left + x, top - y)) continue;
                int i = at(left + x, top - y);
                out[i] = by;
                kind[i] = LETTER;
            }
    }

    /** There is no wall, only what is put on it. */
    void none() {
        Arrays.fill(kind, NOTHING);
        Arrays.fill(out, -1.5f);
    }

    /** Boards around a hole for a picture. */
    void frame(int left, int low, int w, int h) {
        for (int y = -4; y < h + 4; y++)
            for (int x = -4; x < w + 4; x++) {
                if (!in(left + x, low + y)) continue;
                int i = at(left + x, low + y), by = Math.max(Math.max(-x, x - w + 1), Math.max(-y, y - h + 1));
                out[i] = by <= 0 ? 0 : by == 4 ? 0.5f : by == 1 ? 1 : 1.5f;
                kind[i] = by <= 0 ? WALL : FRAME;
            }
    }

    /** Ground to stand on. */
    void ground(int high, float by) {
        for (int y = 0; y < high; y++)
            for (int x = 0; x < wide; x++) {
                out[at(x, y)] = by - (y < high - 1 ? 0.5f : 0);
                kind[at(x, y)] = noise(x, y) > 0.8 ? OLD : WALL;
            }
    }

    /** A row that stands out from side to side, two blocks high. */
    void ledge(int y, float by) {
        for (int x = 0; x < wide; x++)
            for (int k = 0; k < 2; k++) {
                if (!in(x, y + k)) continue;
                out[at(x, y + k)] = by - k * 0.5f;
                kind[at(x, y + k)] = WALL;
            }
    }

    /** From the lowest row to the highest one, broader where a ledge crosses it. */
    void pillar(int x, int broad, int... ledges) {
        for (int y = 0; y < tall; y++) {
            boolean foot = false;
            for (int l : ledges) foot |= y >= l - 2 && y < l + 4;
            for (int k = foot ? -1 : 0; k < broad + (foot ? 1 : 0); k++) {
                if (!in(x + k, y)) continue;
                boolean edge = k <= 0 || k >= broad - 1;
                out[at(x + k, y)] = foot ? 2.5f : edge ? 1 : 1.5f;
                kind[at(x + k, y)] = noise(x + k, y + 40) > 0.8 ? OLD : WALL;
            }
        }
    }

    static int widest(List<boolean[][]> words) {
        return words.stream().mapToInt(w -> w[0].length).max().orElse(1);
    }
}
