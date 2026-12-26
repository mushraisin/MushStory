package dev.mce.client.light;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

/**
 * What light meets in a block (D174): nothing, all of it, leaves with holes, coloured glass, or a few boxes - so a
 * fence, stairs or an open door have a shadow of their own form. Every row of the picture is one form: first what gets
 * through it and how many boxes it has, then the corners of the boxes.
 */
final class LightShapes {
    static final int ALL = 255, LEAVES = 254, WATER = 253, GLASS = 200;
    private static final int BOXES = 8, WIDE = 1 + 2 * BOXES, ROWS = 256;

    private final Map<BlockState, Integer> known = new HashMap<>();
    private final Map<List<AABB>, Integer> rows = new HashMap<>();
    private final ByteBuffer bytes = MemoryUtil.memCalloc(WIDE * ROWS * 4);
    private final int texture = GlStateManager._genTexture();
    private boolean changed = true;

    LightShapes() {
        LightGrid.plain(texture);
        for (DyeColor c : DyeColor.values()) head(GLASS + c.ordinal(), clear(c), 0);
        head(WATER, 0xFFFFFF, 0);
    }

    /** What lets light through keeps its colour, but a bright one. */
    private static int clear(DyeColor c) {
        int rgb = c.getTextureDiffuseColor(), most = Math.max(1, Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255)));
        int out = 0;
        for (int i = 16; i >= 0; i -= 8) out = out << 8 | Math.min(255, (rgb >> i & 255) * 235 / most);
        return out;
    }

    int of(BlockGetter level, BlockPos at, BlockState s) {
        if (s.isAir()) return 0;
        Integer k = known.get(s);
        if (k == null) known.put(s, k = find(level, at, s));
        return k;
    }

    private int find(BlockGetter level, BlockPos at, BlockState s) {
        if (s.getBlock() instanceof LeavesBlock) return LEAVES;
        if (s.getFluidState().is(FluidTags.WATER) && s.getCollisionShape(level, at).isEmpty()) return WATER; // weed in it too
        if (s.is(Blocks.TINTED_GLASS) || s.isSolidRender(level, at)) return ALL;
        boolean pane = s.getBlock() instanceof IronBarsBlock;
        if (s.getBlock() instanceof BeaconBeamBlock dyed && !pane) return GLASS + dyed.getColor().ordinal();
        if (s.getBlock() instanceof HalfTransparentBlock || s.getLightEmission(level, at) > 0) return 0;
        if (s.getRenderShape() == RenderShape.INVISIBLE || pane && !s.is(Blocks.IRON_BARS) && !(s.getBlock() instanceof BeaconBeamBlock))
            return 0;
        // what one walks through is thin: grass, flowers, a torch
        if (s.getCollisionShape(level, at).isEmpty()) return 0;
        List<AABB> boxes = s.getBlock() instanceof FenceBlock ? fence(s) : s.getShape(level, at).toAabbs();
        int lets = !pane ? 0 : s.getBlock() instanceof BeaconBeamBlock dyed ? clear(dyed.getColor()) : 0x606060;
        return row(boxes, lets);
    }

    /** Light goes between the bars of a fence. */
    private static List<AABB> fence(BlockState s) {
        List<AABB> out = new ArrayList<>(List.of(box(6, 0, 6, 10, 16, 10)));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (!s.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d))) continue;
            for (int y : new int[] {6, 12}) {
                double x0 = d.getStepX() < 0 ? 0 : d.getStepX() > 0 ? 10 : 7, x1 = d.getStepX() < 0 ? 6 : d.getStepX() > 0 ? 16 : 9;
                double z0 = d.getStepZ() < 0 ? 0 : d.getStepZ() > 0 ? 10 : 7, z1 = d.getStepZ() < 0 ? 6 : d.getStepZ() > 0 ? 16 : 9;
                out.add(box(x0, y, z0, x1, y + 3, z1));
            }
        }
        return out;
    }

    private static AABB box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new AABB(x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16);
    }

    private int row(List<AABB> all, int lets) {
        if (all.isEmpty()) return 0;
        List<AABB> boxes = all.stream()
                .sorted(Comparator.comparingDouble(b -> -b.getXsize() * b.getYsize() * b.getZsize()))
                .limit(BOXES)
                .toList();
        List<AABB> key = new ArrayList<>(boxes);
        if (lets != 0) key.add(new AABB(lets, 0, 0, lets, 0, 0));
        Integer had = rows.get(key);
        if (had != null) return had;
        int n = rows.size() + 1;
        if (n >= GLASS) return 0;
        rows.put(key, n);
        head(n, lets, boxes.size());
        for (int i = 0; i < boxes.size(); i++) {
            AABB b = boxes.get(i);
            corner(n, 1 + 2 * i, b.minX, b.minY, b.minZ);
            corner(n, 2 + 2 * i, b.maxX, b.maxY, b.maxZ);
        }
        return n;
    }

    private void head(int row, int lets, int boxes) {
        int at = row * WIDE * 4;
        bytes.put(at, (byte) (lets >> 16)).put(at + 1, (byte) (lets >> 8)).put(at + 2, (byte) lets).put(at + 3, (byte) boxes);
        changed = true;
    }

    private void corner(int row, int column, double x, double y, double z) {
        int at = (row * WIDE + column) * 4;
        bytes.put(at, part(x)).put(at + 1, part(y)).put(at + 2, part(z));
    }

    /** 240 is a whole block, so a sixteenth of it is a whole number. */
    private static byte part(double v) {
        return (byte) Math.round(Math.clamp(v, 0, 1) * 240);
    }

    int texture() {
        if (changed) {
            changed = false;
            LightGrid.fill(texture, WIDE, ROWS, GL11.GL_RGBA8, GL11.GL_RGBA, bytes);
        }
        return texture;
    }
}
