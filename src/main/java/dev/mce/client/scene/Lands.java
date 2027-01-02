package dev.mce.client.scene;

import dev.mce.runtime.net.CarryPayloads;
import dev.mce.runtime.net.ScenePayloads;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.LoggerFactory;

/** The blocks of solid pieces as the server has sent them (D276): they are in the world of nobody while the scene goes on. */
public final class Lands {
    private final Map<Integer, Map<String, List<TakenBlocks.Cell>>> all = new HashMap<>();

    public void onLand(CarryPayloads.Land p) {
        // a scene shown anew brings the same once more; its meshes are made already
        if (of(p.scene(), p.prop()).isPresent()) return;
        try {
            all.computeIfAbsent(p.scene(), x -> new HashMap<>()).put(p.prop(), read(ScenePayloads.unzip(p.blocks())));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("MCE/Scene").error("A piece of the world could not be read: {}", p.prop(), e);
        }
    }

    private static List<TakenBlocks.Cell> read(byte[] data) {
        var level = Minecraft.getInstance().level;
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        BlockPos low = b.readBlockPos();
        int n = b.readVarInt();
        List<TakenBlocks.Cell> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            BlockPos at = low.offset(b.readVarInt(), b.readVarInt(), b.readVarInt());
            BlockState state = Block.stateById(b.readVarInt());
            BlockEntity in = null;
            if (b.readBoolean()) {
                CompoundTag tag = b.readNbt();
                in = tag == null ? null : BlockEntity.loadStatic(at, state, tag, level.registryAccess());
                if (in != null) in.setLevel(level);
            }
            out.add(new TakenBlocks.Cell(at, state, in));
        }
        return out;
    }

    Optional<List<TakenBlocks.Cell>> of(int scene, String prop) {
        return Optional.ofNullable(all.getOrDefault(scene, Map.of()).get(prop));
    }

    void over(int scene) {
        all.remove(scene);
    }

    void clear() {
        all.clear();
    }
}
