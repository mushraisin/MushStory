package dev.mce.client.scene;

import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** On top of what really stands there: a slab is lower than a full block (D35). */
public final class BlockTops {
    private BlockTops() {}

    /** The middle of the top of a block, in scene space. */
    public static V3 top(AnchorFrame frame, V3 block) {
        V3 w = frame.toWorld(block);
        BlockPos pos = BlockPos.containing(w.x(), w.y() + 1e-4, w.z());
        var level = Minecraft.getInstance().level;
        var shape = level.getBlockState(pos).getShape(level, pos);
        double top = shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
        return frame.toLocal(new V3(pos.getX() + 0.5, pos.getY() + top, pos.getZ() + 0.5));
    }
}
