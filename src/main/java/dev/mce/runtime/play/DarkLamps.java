package dev.mce.runtime.play;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Blocks that give no light now, though they are lamps (D95). Asked by the light engine from its own threads. */
public final class DarkLamps {
    private final Map<ResourceKey<Level>, Set<Long>> all = new ConcurrentHashMap<>();

    public boolean dark(Level level, BlockPos at) {
        if (all.isEmpty()) return false;
        Set<Long> here = all.get(level.dimension());
        return here != null && here.contains(at.asLong());
    }

    /** The light around it is counted anew. */
    public void put(Level level, BlockPos at, boolean dark) {
        Set<Long> here = all.computeIfAbsent(level.dimension(), k -> ConcurrentHashMap.newKeySet());
        if (dark) here.add(at.asLong());
        else here.remove(at.asLong());
        level.getChunkSource().getLightEngine().checkBlock(at);
    }

    /** The world is left. */
    public void clear() {
        all.clear();
    }
}
