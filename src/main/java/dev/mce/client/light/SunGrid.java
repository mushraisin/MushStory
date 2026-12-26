package dev.mce.client.light;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * What the blocks around the player do to the light of the sun (D212): the forms of {@link LightShapes}, 16 blocks each
 * way as one piece of a picture. A piece is made once and again only when a block in it changes; a second small picture
 * says which pieces are empty or solid, so a ray leaps over them.
 */
public final class SunGrid {
    private static final int WIDE = 12, HIGH = 8, ALL = WIDE * WIDE * HIGH;
    /** Pieces beside each other in the picture; one is 64 dots wide: 4 by 4 layers. */
    private static final int COLUMNS = 36, ROWS = ALL / COLUMNS, PIECE = 64;
    /** So long it may work in one tick, in nanoseconds. */
    private static final long TIME = 1_500_000;

    private static final long NONE = Long.MIN_VALUE;
    /** Pieces where a block has changed since the last look; only the thread of the game touches it. */
    private static final LongOpenHashSet CHANGED = new LongOpenHashSet();

    private final LightShapes shapes = new LightShapes();
    private final int grid = GlStateManager._genTexture(), filled = GlStateManager._genTexture();
    private final long[] have = new long[ALL];
    private final ByteBuffer fill = MemoryUtil.memCalloc(ALL), piece = MemoryUtil.memAlloc(PIECE * PIECE);
    private final java.util.BitSet wet = new java.util.BitSet(ALL);
    private final int[] order;
    private ClientLevel level;
    private int x0, y0, z0, next;
    private boolean ready;

    public SunGrid() {
        LightGrid.plain(grid);
        LightGrid.plain(filled);
        Arrays.fill(have, NONE);
        LightGrid.fill(grid, COLUMNS * PIECE, ROWS * PIECE, GL30.GL_R8, GL11.GL_RED, null);
        // the nearest first
        order = java.util.stream.IntStream.range(0, ALL)
                .boxed()
                .sorted(java.util.Comparator.comparingInt(i -> {
                    int x = i % WIDE - WIDE / 2, z = i / WIDE % WIDE - WIDE / 2, y = i / WIDE / WIDE - HIGH / 2;
                    return x * x + z * z + 2 * y * y;
                }))
                .mapToInt(i -> i)
                .toArray();
    }

    /** A block is another one now. */
    public static void changed(BlockPos at) {
        if (CHANGED.size() < 4096) CHANGED.add(SectionPos.asLong(at));
    }

    public void tick(ClientLevel level, Vec3 eye) {
        if (level != this.level) Arrays.fill(have, NONE);
        this.level = level;
        x0 = Mth.floor((eye.x + 8) / 16) - WIDE / 2;
        y0 = Mth.floor((eye.y + 8) / 16) - HIGH / 2;
        z0 = Mth.floor((eye.z + 8) / 16) - WIDE / 2;
        long end = System.nanoTime() + TIME;
        boolean other = false, all = true;
        for (int i : order) {
            int x = x0 + i % WIDE, z = z0 + i / WIDE % WIDE, y = y0 + i / WIDE / WIDE, slot = slot(x, y, z);
            long key = SectionPos.asLong(x, y, z);
            if (have[slot] == key && !CHANGED.contains(key)) continue;
            if (System.nanoTime() > end) {
                all = false; // what is left has its turn in the next tick
                break;
            }
            other |= make(x, y, z, slot, key);
            CHANGED.remove(key);
        }
        if (all) CHANGED.clear();
        // one of them is looked at anew in every tick, whatever was missed
        next = (next + 1) % ALL;
        have[next] = NONE;
        if (!other && ready) return;
        ready = true;
        LightGrid.fill(filled, COLUMNS, ROWS, GL30.GL_R8, GL11.GL_RED, fill);
    }

    private static int slot(int x, int y, int z) {
        return Math.floorMod(x, WIDE) + WIDE * (Math.floorMod(z, WIDE) + WIDE * Math.floorMod(y, HIGH));
    }

    /** @return whether the picture of the pieces has to be sent */
    private boolean make(int x, int y, int z, int slot, long key) {
        LevelChunk c = level.getChunkSource().getChunkNow(x, z);
        byte was = fill.get(slot);
        int in = c == null ? -1 : c.getSectionIndexFromSectionY(y);
        have[slot] = c == null ? NONE : key;
        wet.clear(slot);
        LevelChunkSection s = in < 0 || in >= c.getSectionsCount() ? null : c.getSection(in);
        if (s == null || s.hasOnlyAir()) return put(slot, was, 0);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        boolean any = false, all = true, water = false;
        for (int by = 0; by < 16; by++)
            for (int bz = 0; bz < 16; bz++)
                for (int bx = 0; bx < 16; bx++) {
                    at.set(x * 16 + bx, y * 16 + by, z * 16 + bz);
                    int k = shapes.of(level, at, s.getBlockState(bx, by, bz));
                    any |= k != 0;
                    water |= k == LightShapes.WATER;
                    all &= k == LightShapes.ALL;
                    piece.put((by / 4 * 16 + bz) * PIECE + by % 4 * 16 + bx, (byte) k);
                }
        wet.set(slot, water);
        if (!any || all) return put(slot, was, any ? 255 : 0);
        GlStateManager._bindTexture(grid);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glTexSubImage2D(
                GlConst.GL_TEXTURE_2D, 0, slot % COLUMNS * PIECE, slot / COLUMNS * PIECE, PIECE, PIECE, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, piece);
        return put(slot, was, 128);
    }

    private boolean put(int slot, byte was, int now) {
        fill.put(slot, (byte) now);
        return was != (byte) now;
    }

    public boolean water() {
        return !wet.isEmpty();
    }

    /** Tells the shader where the eye is in it. */
    public void bind(ShaderInstance s, Vec3 eye) {
        s.setSampler("Grid", grid);
        s.setSampler("Filled", filled);
        s.setSampler("Shapes", shapes.texture());
        s.safeGetUniform("Inside").set((float) (eye.x - x0 * 16), (float) (eye.y - y0 * 16), (float) (eye.z - z0 * 16));
        s.safeGetUniform("First").set(Math.floorMod(x0, WIDE), Math.floorMod(y0, HIGH), (float) Math.floorMod(z0, WIDE));
    }
}
