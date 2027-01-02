package dev.mce.client.light;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;

/**
 * What the blocks around a lamp do to light (D76, D174), for the shader: a picture with the layers of a cube beside each
 * other, one point a block, which is a form of {@link LightShapes} and how much light of the sky and of blocks is there. The cube is a little larger than needed, so a lamp
 * that moves does not renew it at once.
 */
final class LightGrid {
    private static final int SPARE = 4, MOST = 68;
    private static final long OLD = 400;

    final int size, columns;
    final int texture;
    BlockPos from = BlockPos.ZERO;
    long used;
    private long made = Long.MIN_VALUE / 2;
    /** So often it was looked at; the light of new land comes a little later than its blocks. */
    private int times;

    LightGrid(int size) {
        this.size = size;
        columns = (int) Math.ceil(Math.sqrt(size));
        texture = GlStateManager._genTexture();
        plain(texture);
    }

    /** Its points are numbers, so nothing between them is wanted. */
    static void plain(int texture) {
        GlStateManager._bindTexture(texture);
        for (int what : new int[] {GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_TEXTURE_MAG_FILTER})
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, what, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
    }

    static void fill(int texture, int wide, int high, int inside, int kind, ByteBuffer b) {
        GlStateManager._bindTexture(texture);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glTexImage2D(GlConst.GL_TEXTURE_2D, 0, inside, wide, high, 0, kind, GL11.GL_UNSIGNED_BYTE, b);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    static int size(double range) {
        return Math.min(MOST, 2 * (int) Math.ceil(range) + 1 + 2 * SPARE);
    }

    /** The lamp has left the middle too far. */
    boolean away(BlockPos lamp) {
        int half = size / 2;
        return Math.abs(lamp.getX() - from.getX() - half) > SPARE
                || Math.abs(lamp.getY() - from.getY() - half) > SPARE
                || Math.abs(lamp.getZ() - from.getZ() - half) > SPARE;
    }

    /** Where blocks have changed lately and when, the last ones over the first. */
    private static final BlockPos[] CHANGED = new BlockPos[256];

    private static final long[] WHEN = new long[256];
    private static int changes;

    static void changed(BlockPos at) {
        CHANGED[changes & 255] = at.immutable();
        WHEN[changes++ & 255] = net.minecraft.Util.getMillis();
    }

    /** @param world of the world, where it is known what changes; else it is looked again and again */
    boolean old(long now, boolean world) {
        if (!world) return now - made > OLD;
        if (now - made > OLD << Math.min(4, times)) return true; // land that has come later
        for (int i = 0; i < CHANGED.length; i++) {
            BlockPos p = CHANGED[i];
            if (p == null || WHEN[i] < made) continue;
            int x = p.getX() - from.getX(), y = p.getY() - from.getY(), z = p.getZ() - from.getZ();
            if (x >= 0 && y >= 0 && z >= 0 && x < size && y < size && z < size) return true;
        }
        return false;
    }

    /** @param from its corner */
    void make(BlockGetter level, BlockPos from, LightShapes shapes, long now) {
        made = now;
        times = this.from.equals(from) ? times + 1 : 0;
        this.from = from;
        int rows = Math.ceilDiv(size, columns), wide = columns * size;
        ByteBuffer b = MemoryUtil.memCalloc(3 * wide * rows * size);
        boolean world = level instanceof BlockAndTintGetter;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = 0; y < size; y++) {
            int left = y % columns * size, top = y / columns * size;
            for (int z = 0; z < size; z++)
                for (int x = 0; x < size; x++) {
                    at.set(from.getX() + x, from.getY() + y, from.getZ() + z);
                    int i = 3 * ((top + z) * wide + left + x), kind = shapes.of(level, at, level.getBlockState(at));
                    b.put(i, (byte) kind);
                    if (!world || kind == LightShapes.ALL) continue;
                    b.put(i + 1, (byte) (17 * ((BlockAndTintGetter) level).getBrightness(LightLayer.SKY, at)));
                    b.put(i + 2, (byte) (17 * ((BlockAndTintGetter) level).getBrightness(LightLayer.BLOCK, at)));
                }
        }
        fill(texture, wide, rows * size, GL11.GL_RGB8, GL11.GL_RGB, b);
        MemoryUtil.memFree(b);
    }

    void close() {
        GlStateManager._deleteTexture(texture);
    }
}
