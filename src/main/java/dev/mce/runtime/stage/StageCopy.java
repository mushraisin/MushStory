package dev.mce.runtime.stage;

import dev.mce.runtime.npc.Reach;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Copies the land around an author into a location (D214), a little in every tick. Water comes last, when what holds it
 * is there, and does not run over the edge.
 */
public final class StageCopy {
    /** Blocks to each side, how deep under the lowest ground, and milliseconds of a tick. */
    private static final int SIDE = 56, DEEP = 10;

    private static final long EACH = 12;
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private static final List<StageCopy> ALL = new ArrayList<>();

    private final java.util.UUID who;
    private final ServerLevel from, to;
    private final BlockPos middle, way;
    private final String name;
    private int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
    private int done = -1, told;

    private StageCopy(ServerPlayer p, ServerLevel to, BlockPos at, String name) {
        who = p.getUUID();
        from = p.serverLevel();
        this.to = to;
        middle = p.blockPosition();
        way = at.subtract(middle);
        this.name = name;
    }

    static void begin(ServerPlayer p, ServerLevel to, BlockPos at, String name) {
        ALL.add(new StageCopy(p, to, at, name));
    }

    static void stop(String name) {
        ALL.removeIf(c -> c.name.equals(name));
    }

    public static void clear() {
        ALL.clear();
    }

    public static void tick() {
        if (ALL.isEmpty()) return;
        StageCopy c = ALL.getFirst();
        if (!c.step()) return;
        ALL.remove(c);
        ServerPlayer p = c.player();
        if (p == null) return;
        Stages.answer(p, "go", c.name);
        p.displayClientMessage(Component.translatable("mce.stage.copied"), true);
    }

    private ServerPlayer player() {
        return from.getServer().getPlayerList().getPlayer(who);
    }

    /** True: all of it is there. */
    private boolean step() {
        int wide = 2 * SIDE + 1, area = wide * wide;
        if (from.getServer().getTickCount() % 40 == 0) {
            Reach.hold(from, middle.getCenter(), (SIDE >> 4) + 1);
            Reach.hold(to, middle.offset(way).getCenter(), (SIDE >> 4) + 1);
        }
        if (done < 0) {
            if (!loaded(from, middle) || !loaded(to, middle.offset(way))) return false;
            measure();
            done = 0;
        }
        long end = System.nanoTime() + EACH * 1_000_000;
        while (done < 2 * area && System.nanoTime() < end) {
            int i = done % area, x = i % wide - SIDE, z = i / wide - SIDE;
            column(x, z, done >= area);
            done++;
        }
        ServerPlayer p = player();
        int now = done * 50 / area;
        if (p != null && now != told) p.displayClientMessage(Component.translatable("mce.stage.copying", told = now), true);
        if (done < 2 * area) return false;
        things();
        return true;
    }

    /** All the land is there: asking for a piece that is not would stop the server until it is made. */
    private static boolean loaded(ServerLevel level, BlockPos at) {
        for (int x = at.getX() - SIDE >> 4; x <= at.getX() + SIDE >> 4; x++)
            for (int z = at.getZ() - SIDE >> 4; z <= at.getZ() + SIDE >> 4; z++)
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
        return true;
    }

    /** From under the lowest ground up to the highest thing that stands on it. */
    private void measure() {
        for (int x = -SIDE; x <= SIDE; x += 2)
            for (int z = -SIDE; z <= SIDE; z += 2) {
                int bx = middle.getX() + x, bz = middle.getZ() + z;
                low = Math.min(low, from.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz));
                high = Math.max(high, from.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz));
            }
        low = Math.max(from.getMinBuildHeight(), Math.min(low, middle.getY()) - DEEP);
        high = Math.min(from.getMaxBuildHeight() - 1, Math.max(high, middle.getY() + 8) + 1);
    }

    private void column(int x, int z, boolean water) {
        boolean edge = Math.abs(x) == SIDE || Math.abs(z) == SIDE;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = low; y <= high; y++) {
            at.set(middle.getX() + x, y, middle.getZ() + z);
            BlockState b = from.getBlockState(at);
            if (b.isAir() || b.getBlock() instanceof LiquidBlock != water) continue;
            if (y == low && (water || b.getBlock() instanceof FallingBlock)) b = Blocks.STONE.defaultBlockState();
            else if (water && edge) b = Blocks.BARRIER.defaultBlockState();
            BlockPos there = at.offset(way);
            to.setBlock(there, b, QUIET);
            BlockEntity had = b.hasBlockEntity() ? from.getBlockEntity(at) : null;
            BlockEntity now = had == null ? null : to.getBlockEntity(there);
            if (now == null) continue;
            now.loadWithComponents(had.saveWithoutMetadata(from.registryAccess()), to.registryAccess());
            now.setChanged();
            to.sendBlockUpdated(there, b, b, Block.UPDATE_CLIENTS);
        }
    }

    /** Pictures on the walls, frames and stands are a part of a place too. */
    private void things() {
        AABB box = new AABB(middle).inflate(SIDE, 0, SIDE).setMinY(low).setMaxY(high);
        Vec3 by = Vec3.atLowerCornerOf(way);
        for (Entity e : from.getEntities((Entity) null, box, StageCopy::still)) {
            CompoundTag tag = new CompoundTag();
            if (!e.save(tag)) continue;
            tag.remove("UUID");
            if (e instanceof HangingEntity h) {
                BlockPos on = h.getPos().offset(way);
                tag.putInt("TileX", on.getX());
                tag.putInt("TileY", on.getY());
                tag.putInt("TileZ", on.getZ());
            }
            Entity made = EntityType.loadEntityRecursive(tag, to, n -> {
                n.moveTo(e.position().add(by));
                return n;
            });
            if (made != null) to.addFreshEntity(made);
        }
    }

    private static boolean still(Entity e) {
        return e instanceof HangingEntity || e instanceof ArmorStand || e instanceof Display;
    }
}
