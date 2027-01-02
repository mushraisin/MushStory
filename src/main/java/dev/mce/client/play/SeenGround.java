package dev.mce.client.play;

import dev.mce.runtime.terrain.WaveLand;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Blocks changed only in the copy of the world this client has, while the author looks at what will happen (D280). */
final class SeenGround {
    private record Was(BlockState before, BlockState now) {}

    private final Map<BlockPos, Was> all = new LinkedHashMap<>();
    private ClientLevel level;

    void put(BlockPos at, BlockState s) {
        ClientLevel here = Minecraft.getInstance().level;
        if (here == null) return;
        if (level != here) all.clear();
        level = here;
        Was had = all.get(at);
        BlockState before = had == null ? here.getBlockState(at) : had.before;
        all.put(at.immutable(), new Was(before, s));
        here.setBlock(at, s, WaveLand.QUIET);
    }

    /** All as it is; what the server has changed meanwhile stays. */
    void back() {
        if (level != null && level == Minecraft.getInstance().level)
            all.forEach((at, w) -> {
                if (level.getBlockState(at) == w.now) level.setBlock(at, w.before, WaveLand.QUIET);
            });
        all.clear();
    }
}
