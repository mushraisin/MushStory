package dev.mce.runtime.scene;

import dev.mce.data.model.Prop;
import dev.mce.data.model.V3;
import dev.mce.MceServices;
import dev.mce.runtime.net.CarryPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.scene.CarriedStore.Cell;
import dev.mce.runtime.scene.CarriedStore.Load;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.story.StoryWorld;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The solid pieces of one live scene (D276). Their blocks leave the world while it goes on, so nobody bumps into what is
 * not there; the clients get them as a parcel, draw them where the scene has them, and let the player stand on them.
 */
final class CarriedLand {
    /** Blocks that are not air, at most. */
    static final int MOST = 24000;
    /** No drops, no falling torches, no water that wakes. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private record Piece(Prop prop, Load load, byte[] parcel) {}

    /** Whoever moves pieces again and again knows what was where they stand (D279). */
    interface Keeper {
        /** Whose change of the world it is, for a new beginning of the story. */
        String where(String scene);

        boolean takes(BlockState state);

        /** What is at this place when they have left it. */
        BlockState under(BlockPos at);

        /** They come down on this. */
        void covers(BlockPos at, BlockState was);
    }

    private static final Keeper NOBODY = new Keeper() {
        @Override
        public String where(String scene) {
            return scene;
        }

        @Override
        public boolean takes(BlockState state) {
            return true;
        }

        @Override
        public BlockState under(BlockPos at) {
            return Blocks.AIR.defaultBlockState();
        }

        @Override
        public void covers(BlockPos at, BlockState was) {}
    };

    Keeper keeper = NOBODY;
    private final Passengers aboard;
    private final SceneInstance scene;
    private final List<Piece> pieces = new ArrayList<>();
    private boolean lifted;

    CarriedLand(SceneInstance scene) {
        this.scene = scene;
        aboard = new Passengers(scene);
    }

    boolean none() {
        return pieces.isEmpty();
    }

    /** Looks at what stands there. Nothing changes yet: the clients have to draw the pieces first. */
    void take() {
        if (!scene.live()) return;
        for (Prop p : scene.timeline.definition().props()) {
            if (!p.solid() || p.blocks().isEmpty()) continue;
            Load load = look(p.blocks().get());
            if (!load.cells().isEmpty()) pieces.add(new Piece(p, load, parcel(load)));
        }
    }

    private Load look(Prop.Region r) {
        ServerLevel level = scene.level;
        BlockPos a = block(r.from()), b = block(r.to());
        List<Cell> cells = new ArrayList<>();
        for (BlockPos at : BlockPos.betweenClosed(a, b)) {
            if (cells.size() >= MOST) break;
            BlockState state = level.getBlockState(at);
            if (state.isAir() || state.getDestroySpeed(level, at) < 0) continue; // the floor of the world stays
            if (!keeper.takes(state)) continue;
            if (state.getBlock() instanceof ButtonBlock || state.getBlock() instanceof PressurePlateBlock)
                state = state.setValue(BlockStateProperties.POWERED, false); // nobody would let it go later
            BlockEntity in = level.getBlockEntity(at);
            cells.add(new Cell(
                    at.immutable(), state, in == null ? null : in.saveWithFullMetadata(level.registryAccess())));
        }
        List<CompoundTag> hung = new ArrayList<>();
        for (HangingEntity h : hung(AABB.encapsulatingFullBlocks(a, b))) {
            CompoundTag tag = new CompoundTag();
            if (h.save(tag)) hung.add(tag);
        }
        return new Load(level.dimension(), cells, hung);
    }

    private List<HangingEntity> hung(AABB room) {
        return scene.level.getEntitiesOfClass(HangingEntity.class, room.inflate(0.1));
    }

    private static BlockPos low(Load load) {
        return load.cells().stream().map(Cell::pos).reduce(BlockPos::min).orElseThrow();
    }

    private static AABB room(Load load) {
        BlockPos high = load.cells().stream().map(Cell::pos).reduce(BlockPos::max).orElseThrow();
        return AABB.encapsulatingFullBlocks(low(load), high);
    }

    private BlockPos block(V3 at) {
        V3 w = scene.frame.toWorld(at);
        return BlockPos.containing(w.x(), w.y() + 1e-4, w.z());
    }

    /** Places from the lowest corner, kinds of blocks as the game numbers them, and what a client sees of chests and signs. */
    private byte[] parcel(Load load) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        try {
            BlockPos low = low(load);
            b.writeBlockPos(low);
            b.writeVarInt(load.cells().size());
            for (Cell c : load.cells()) {
                BlockPos d = c.pos().subtract(low);
                b.writeVarInt(d.getX());
                b.writeVarInt(d.getY());
                b.writeVarInt(d.getZ());
                b.writeVarInt(Block.getId(c.state()));
                BlockEntity in = c.inside() == null ? null : scene.level.getBlockEntity(c.pos());
                b.writeBoolean(in != null);
                if (in != null) {
                    CompoundTag seen = in.getUpdateTag(scene.level.registryAccess());
                    var type = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(in.getType());
                    seen.putString("id", String.valueOf(type));
                    b.writeNbt(seen);
                }
            }
            byte[] out = new byte[b.readableBytes()];
            b.readBytes(out);
            return dev.mce.runtime.net.ScenePayloads.gzip(out);
        } finally {
            b.release();
        }
    }

    void send(ServerPlayer p) {
        for (Piece x : pieces)
            MceNetwork.send(p, new CarryPayloads.Land(scene.id, x.prop.id(), x.parcel));
        aboard.send(p);
    }

    /** Whoever stands on them and is no player goes with them. */
    void tick() {
        if (lifted) aboard.tick();
    }

    /** They leave the world. */
    void lift() {
        MinecraftServer server = scene.level.getServer();
        for (Piece x : pieces) {
            CarriedStore.get(server).add(server, x.load);
            hung(room(x.load)).forEach(HangingEntity::discard);
            aboard.take(x.prop.id(), x.load.cells(), room(x.load));
            x.load.cells().forEach(c -> vacant(c.pos()));
        }
        lifted = true;
    }

    private static void empty(ServerLevel level, BlockPos at) {
        Clearable.tryClear(level.getBlockEntity(at)); // else a chest throws everything out
        level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET);
    }

    private void vacant(BlockPos at) {
        empty(scene.level, at);
        BlockState under = keeper.under(at);
        if (!under.isAir()) scene.level.setBlock(at, under, QUIET);
    }

    /** The scene is over. @param cut somebody has stopped it: then all is as before */
    void end(boolean cut) {
        if (!lifted) return;
        lifted = false;
        aboard.end(cut);
        MinecraftServer server = scene.level.getServer();
        String where = keeper.where("scene " + scene.sceneId);
        for (Piece x : pieces) {
            put(scene.level, x.load, true);
            Prop.After after = cut ? Prop.After.BACK : x.prop.after();
            if (after != Prop.After.BACK) {
                // what the story changes for good is known to it, so a new beginning can undo it
                for (Cell c : x.load.cells())
                    MceServices.get().progress().world().change(scene.level, c.pos(), where, () -> vacant(c.pos()));
                hung(room(x.load)).forEach(HangingEntity::discard);
                if (after == Prop.After.LANDS) land(x, where);
            }
            CarriedStore.get(server).remove(server, x.load);
        }
        pieces.clear();
    }

    /** Where they are put when the piece stays where it has come to: turned by whole quarters, so there are no holes. */
    private void land(Piece x, String where) {
        var props = scene.timeline.props();
        var seen = props.at(x.prop.id(), scene.clock.tick(), props.rough()).orElse(null);
        if (seen == null) return;
        V3 pivot = x.prop.turnsAround(), from = x.prop.blocks().orElseThrow().origin();
        V3 to = seen.origin().point(pivot);
        Turned turn = Turned.of(seen.origin().turn(), Math.round(scene.frame.yaw() / 90));
        // one block is rounded, the others keep their distance to it
        BlockPos low = low(x.load);
        V3 was = scene.frame.toLocal(new V3(low.getX() + 0.5, low.getY() + 0.5, low.getZ() + 0.5));
        V3 local = new V3(was.x() - from.x() - pivot.x(), was.y() - from.y() - pivot.y(), was.z() - from.z() - pivot.z());
        V3 w = scene.frame.toWorld(new Place(to, seen.origin().turn()).point(local));
        BlockPos first = BlockPos.containing(w.x(), w.y(), w.z());
        for (Cell c : x.load.cells()) {
            BlockPos at = first.offset(turn.cell(c.pos().subtract(low)));
            if (scene.level.isOutsideBuildHeight(at)) continue;
            MceServices.get().progress().world().change(scene.level, at, where, () -> {
                keeper.covers(at, scene.level.getBlockState(at));
                empty(scene.level, at);
                one(scene.level, at, turn.state(c.state(), scene.level, at), c.inside());
                BlockEntity holder = scene.level.getBlockEntity(at);
                if (holder != null) holder.getPersistentData().putBoolean(StoryWorld.LANDED, true);
            });
        }
    }

    /** @param whole also where something stands now; else only where it is empty */
    static void put(ServerLevel level, Load load, boolean whole) {
        for (Cell c : load.cells())
            if (whole || level.getBlockState(c.pos()).isAir()) one(level, c.pos(), c.state(), c.inside());
        for (CompoundTag h : load.hung())
            EntityType.create(h, level).ifPresent(e -> {
                if (level.getEntity(e.getUUID()) == null) level.addFreshEntity(e);
            });
    }

    private static void one(ServerLevel level, BlockPos at, BlockState state, CompoundTag inside) {
        level.setBlock(at, state, QUIET);
        BlockEntity holder = inside == null ? null : level.getBlockEntity(at);
        if (holder == null) return;
        holder.loadWithComponents(inside, level.registryAccess());
        holder.setChanged();
        level.sendBlockUpdated(at, state, state, Block.UPDATE_CLIENTS);
    }
}
