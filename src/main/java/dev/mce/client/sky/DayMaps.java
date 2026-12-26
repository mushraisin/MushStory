package dev.mce.client.sky;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Where the clouds are, and how high the land around the player is: from that the shadows are known (D198). */
final class DayMaps {
    private static final int SKY = 512, LAND = 256, CHUNKS = LAND / 16;

    private DynamicTexture heaps, land;
    private final int[] highest = new int[CHUNKS * CHUNKS];
    private int next;

    /** A picture that goes on without an end: how much cloud there is, and in blue a little unevenness. */
    int heaps() {
        if (heaps != null) return heaps.getId();
        Random r = new Random(42);
        float[] n = new float[SKY * SKY];
        float[][] parts = {field(r, 46), field(r, 118), field(r, 312), field(r, 460)};
        for (int i = 0; i < n.length; i++) n[i] = parts[0][i] * 0.50f + parts[1][i] * 0.31f + parts[2][i] * 0.19f;
        NativeImage image = new NativeImage(SKY, SKY, false);
        for (int i = 0; i < n.length; i++) image.setPixelRGBA(i % SKY, i / SKY, of((int) (n[i] * 65535), parts[3][i]));
        heaps = new DynamicTexture(image);
        return heaps.getId();
    }

    /** Soft noise with so many cells across. */
    private static float[] field(Random r, int cells) {
        float[] at = new float[cells * cells], out = new float[SKY * SKY];
        for (int i = 0; i < at.length; i++) at[i] = r.nextFloat();
        for (int y = 0; y < SKY; y++)
            for (int x = 0; x < SKY; x++) {
                float u = x * cells / (float) SKY, v = y * cells / (float) SKY;
                int i = (int) u, k = (int) v, i1 = (i + 1) % cells, k1 = (k + 1) % cells;
                float a = u - i, b = v - k;
                a = a * a * (3 - 2 * a);
                b = b * b * (3 - 2 * b);
                out[y * SKY + x] = Mth.lerp(b, Mth.lerp(a, at[k * cells + i], at[k * cells + i1]), Mth.lerp(a, at[k1 * cells + i], at[k1 * cells + i1]));
            }
        return out;
    }

    private static int of(int v, float blue) {
        int c = Mth.clamp(v, 0, 65535);
        return 0xFF000000 | (int) (blue * 255) << 16 | (c & 255) << 8 | c >> 8;
    }

    /** How high the land is; a part of it is looked at in every tick. */
    void look(ClientLevel level, int x, int z, boolean all) {
        if (land == null) land = new DynamicTexture(new NativeImage(LAND, LAND, true));
        NativeImage image = land.getPixels();
        int cx = (x >> 4) - CHUNKS / 2, cz = (z >> 4) - CHUNKS / 2, n = CHUNKS * CHUNKS;
        for (int i = 0; i < (all ? n : 24); i++, next = (next + 1) % n) {
            int px = cx + next % CHUNKS, pz = cz + next / CHUNKS;
            chunk(level, px, pz, image);
        }
        land.upload();
    }

    private void chunk(ClientLevel level, int px, int pz, NativeImage image) {
        LevelChunk c = level.getChunkSource().getChunkNow(px, pz);
        int most = -64, low = level.getMinBuildHeight();
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) {
                int h = c == null ? low : c.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
                most = Math.max(most, h);
                image.setPixelRGBA((px * 16 + x) & 255, (pz * 16 + z) & 255, of(Math.max(0, h + 64), 0));
            }
        highest[Math.floorMod(pz, CHUNKS) * CHUNKS + Math.floorMod(px, CHUNKS)] = most;
    }

    int land() {
        return land == null ? 0 : land.getId();
    }

    /** Over this nothing makes a shadow. */
    int roof() {
        int m = -64;
        for (int h : highest) m = Math.max(m, h);
        return m;
    }

    /** Whether a cloud is between the sun and the place, 0 to 1; as the shader counts it. */
    float over(double x, double z, float much) {
        if (heaps == null || heaps.getPixels() == null) return 0;
        int c = heaps.getPixels().getPixelRGBA((int) Math.floor(x / 9) & 511, (int) Math.floor(z / 9) & 511);
        float n = ((c & 255) * 256 + (c >> 8 & 255)) / 65535f - (0.79f - 0.46f * much);
        return much <= 0 ? 0 : Mth.clamp(n * 12, 0, 1);
    }
}
