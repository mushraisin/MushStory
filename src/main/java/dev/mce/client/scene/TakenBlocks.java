package dev.mce.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.data.model.Prop;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Pieces of the world a scene moves (D35). They go away only in the copy of the world this client has,
 * so nothing can be lost: the server never hears of it, and what is loaded anew is whole.
 */
final class TakenBlocks {
    private static final int MOST = 24000;
    /** Seen at once, without drops, sounds or changes of the neighbours. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    record Cell(BlockPos pos, BlockState state, BlockEntity data) {}

    /** @param deck for a piece the server has really taken out of the world (D276), else null */
    private record Piece(
            Prop.Region region, AnchorFrame frame, ClientLevel level, List<Cell> cells, PieceMesh mesh, Deck deck) {}

    private final Map<String, Piece> pieces = new HashMap<>();

    /** @param sent the blocks the server has sent for a thing, if any */
    void follow(int scene, Collection<Prop> props, AnchorFrame frame, Function<String, Optional<List<Cell>>> sent) {
        ClientLevel level = Minecraft.getInstance().level;
        Map<String, Prop.Region> now = new HashMap<>();
        props.forEach(p -> p.blocks().ifPresent(b -> now.put(p.id(), b)));
        boolean same = now.size() == pieces.size()
                && now.entrySet().stream().allMatch(e -> {
                    Piece p = pieces.get(e.getKey());
                    return p != null
                            && !p.cells.isEmpty()
                            && p.region.equals(e.getValue())
                            && p.frame.equals(frame)
                            && p.level == level
                            && (p.deck != null && p.deck.scene == scene
                                    || level.getBlockState(p.cells.getFirst().pos).isAir()); // else it was loaded anew
                });
        if (same) return;
        release();
        // the scene may put them there in its first tick, so it looks again until something is there
        now.forEach((id, region) -> pieces.put(
                id,
                sent.apply(id)
                        .map(cells -> given(level, region, frame, cells, new Deck(scene, id, cells)))
                        .orElseGet(() -> take(level, region, frame))));
    }

    /** The server has already taken it; it only has to be drawn. */
    private static Piece given(ClientLevel level, Prop.Region region, AnchorFrame frame, List<Cell> cells, Deck deck) {
        BlockPos a = block(frame.toWorld(region.from())), b = block(frame.toWorld(region.to()));
        PieceMesh mesh = PieceMesh.of(level, cells, BlockPos.min(a, b), BlockPos.max(a, b));
        return new Piece(region, frame, level, cells, mesh, deck);
    }

    Optional<Deck> deck(String id) {
        return Optional.ofNullable(pieces.get(id)).map(p -> p.deck);
    }

    private static Piece take(ClientLevel level, Prop.Region region, AnchorFrame frame) {
        BlockPos a = block(frame.toWorld(region.from())), b = block(frame.toWorld(region.to()));
        List<Cell> cells = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            if (cells.size() >= MOST) break;
            BlockState state = level.getBlockState(p);
            if (!state.isAir()) cells.add(new Cell(p.immutable(), state, level.getBlockEntity(p)));
        }
        PieceMesh mesh = PieceMesh.of(level, cells, BlockPos.min(a, b), BlockPos.max(a, b)); // with the light they had there
        for (Cell c : cells) level.setBlock(c.pos, Blocks.AIR.defaultBlockState(), QUIET);
        return new Piece(region, frame, level, cells, mesh, null);
    }

    private static BlockPos block(V3 w) {
        return BlockPos.containing(w.x(), w.y() + 1e-4, w.z());
    }

    /** Puts everything back where nobody has built something else meanwhile. */
    void release() {
        for (Piece p : pieces.values()) {
            p.mesh.close();
            if (p.deck != null || p.level != Minecraft.getInstance().level) continue;
            for (Cell c : p.cells) {
                if (!p.level.getBlockState(c.pos).isAir()) continue;
                p.level.setBlock(c.pos, c.state, QUIET);
                if (c.data != null) {
                    c.data.clearRemoved();
                    p.level.setBlockEntity(c.data);
                }
            }
        }
        pieces.clear();
    }

    /** {@code from}: the place in the world the pose stands at when nothing has moved. */
    void render(
            Prop p,
            Vec3 from,
            PieceMesh.Way way,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light) {
        Piece piece = pieces.get(p.id());
        if (piece == null) return;
        piece.mesh.draw(p.breaks(), way, from, pose);
        if (way.apart() > 0.02f) return; // chests and signs are the first to go
        Minecraft mc = Minecraft.getInstance();
        for (Cell c : piece.cells) {
            if (c.data == null) continue;
            pose.pushPose();
            pose.translate(c.pos.getX() - from.x, c.pos.getY() - from.y, c.pos.getZ() - from.z);
            ThingLook.own(mc, c.data, partial, pose, buffers, light);
            pose.popPose();
        }
    }
}
