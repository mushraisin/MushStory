package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Unwatched;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Waits until nobody looks at a place, then something is different there (D112). */
final class UnseenRun extends OwnRun<Unwatched.Unseen> {
    /** So long nobody may look, in ticks: a quick glance aside does not count. */
    private static final int SURE = 6;

    private static final int DOOR = 9;

    private BlockPos at;
    private int age, away, done;
    /** They have been there and could have seen it as it was. */
    private boolean known;

    UnseenRun(Unwatched.Unseen what) {
        super(what);
    }

    private boolean door() {
        return what.does() == Unwatched.Does.SHUT || what.does() == Unwatched.Does.OPEN;
    }

    private boolean behind() {
        return what.pos().isEmpty() && what.anchor().isEmpty();
    }

    private BlockPos find(ServerPlayer p) {
        if (at != null) return at;
        if (behind()) return door() ? door(p, p.blockPosition(), true) : p.blockPosition();
        List<Vec3> spot = points(p, List.of(what.pos().orElse(V3.ZERO)), what.anchor());
        if (spot.isEmpty()) return null;
        BlockPos b = BlockPos.containing(spot.get(0).add(0, 0.01, 0));
        return at = door() && !works(p.serverLevel().getBlockState(b)) ? door(p, b, false) : b;
    }

    private boolean works(BlockState s) {
        return s.hasProperty(BlockStateProperties.OPEN)
                && s.getValue(BlockStateProperties.OPEN) == (what.does() == Unwatched.Does.SHUT);
    }

    /** The nearest one that is not yet as it should be. */
    private BlockPos door(ServerPlayer p, BlockPos around, boolean back) {
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        BlockPos best = null;
        for (BlockPos b : BlockPos.withinManhattan(around, back ? DOOR : 3, 2, back ? DOOR : 3)) {
            BlockState s = p.serverLevel().getBlockState(b);
            if (!works(s)) continue;
            if (back && b.getCenter().subtract(p.position()).dot(look) > -0.8) continue;
            if (best == null || b.distSqr(around) < best.distSqr(around)) best = b.immutable();
        }
        return best;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (busy(p) || ++age < what.delay() * 20) return true;
        BlockPos b = find(p);
        ServerLevel level = p.serverLevel();
        if (b == null || p.position().distanceTo(b.getCenter()) > what.near()) {
            away = 0;
            return true;
        }
        boolean nothing = behind() && !door();
        AABB box = new AABB(b).expandTowards(0, door() ? 1 : 0, 0);
        boolean seen = !nothing && Gaze.on(level, box, x -> true) && Gaze.lit(level, box);
        if (seen) known = true;
        away = seen ? 0 : away + 1;
        if (away < SURE) return true;
        // a door behind the back of the player shuts when they are through and not in the way
        if (door() && !level.getEntities(null, box.inflate(0.4)).isEmpty()) return true;
        if (what.does() == Unwatched.Does.MOVE && what.times() != 1 && !known) return true;
        if (!change(p, level, b)) return what.times() != 1;
        age = away = 0;
        known = false;
        Actions.run(p, what.then(), where);
        return what.times() == 0 || ++done < what.times();
    }

    /** @return false when it cannot be done here */
    private boolean change(ServerPlayer p, ServerLevel level, BlockPos b) {
        BlockState s = level.getBlockState(b);
        switch (what.does()) {
            case NOTHING -> sound(level, b, null, 1);
            case SHUT, OPEN -> {
                boolean open = what.does() == Unwatched.Does.OPEN;
                if (!works(s)) return false;
                BlockPos other = s.hasProperty(DoorBlock.HALF)
                        ? s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? b.above() : b.below()
                        : b;
                for (BlockPos one : List.of(b, other)) {
                    BlockState was = level.getBlockState(one);
                    if (was.is(s.getBlock())) put(level, one, was.setValue(BlockStateProperties.OPEN, open));
                }
                sound(level, b, open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE, 0.7f);
            }
            case MOVE -> {
                BlockPos to = to(p, b);
                if (s.isAir() || !level.getBlockState(to).canBeReplaced()) return false;
                if (!level.getEntities(null, new AABB(to)).isEmpty()) return false;
                BlockEntity holder = level.getBlockEntity(b);
                var inside = holder == null ? null : holder.saveWithFullMetadata(level.registryAccess());
                put(level, to, s);
                if (inside != null && level.getBlockEntity(to) != null)
                    level.getBlockEntity(to).loadWithComponents(inside, level.registryAccess());
                level.removeBlockEntity(b);
                put(level, b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                at = to;
                sound(level, to, s.getSoundType().getHitSound(), 0.5f);
            }
            case TURN -> {
                BlockState to = turned(s, p.position().subtract(b.getCenter()));
                if (to == s) return false;
                put(level, b, to);
                sound(level, b, s.getSoundType().getHitSound(), 0.6f);
            }
            case SWAP -> {
                Block now = what.block().map(BuiltInRegistries.BLOCK::get).orElse(null);
                if (now == null) return false;
                put(level, b, now.withPropertiesOf(s));
                sound(level, b, null, 1);
            }
        }
        return true;
    }

    private BlockPos to(ServerPlayer p, BlockPos b) {
        if (what.to().isPresent()) {
            V3 v = what.to().get();
            return b.offset(Mth.floor(v.x() + 0.5), Mth.floor(v.y() + 0.5), Mth.floor(v.z() + 0.5));
        }
        Vec3 way = p.position().subtract(b.getCenter());
        return b.relative(Direction.getNearest(way.x, 0, way.z));
    }

    /** The front to where the player is. */
    private static BlockState turned(BlockState s, Vec3 way) {
        if (s.hasProperty(SkullBlock.ROTATION))
            return s.setValue(
                    SkullBlock.ROTATION,
                    RotationSegment.convertToSegment((float) Math.toDegrees(Math.atan2(-way.x, way.z)) + 180));
        Direction to = Direction.getNearest(way.x, 0, way.z);
        for (var facing : List.of(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.FACING))
            if (s.hasProperty(facing)) return s.setValue(facing, to);
        return s;
    }

    private void put(ServerLevel level, BlockPos b, BlockState to) {
        // the neighbours are not asked: half a door would fall out
        MceServices.get()
                .progress()
                .world()
                .change(level, b, where, () -> level.setBlock(b, to, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    private void sound(ServerLevel level, BlockPos b, SoundEvent usual, float pitch) {
        SoundEvent s =
                what.sound().flatMap(BuiltInRegistries.SOUND_EVENT::getOptional).orElse(usual);
        if (s != null)
            level.playSound(null, b, s, SoundSource.BLOCKS, 1, what.sound().isPresent() ? 1 : pitch);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("done", done);
        o.addProperty("age", age);
        if (at != null) o.addProperty("at", at.asLong());
    }

    @Override
    protected void load(JsonObject o) {
        done = o.has("done") ? o.get("done").getAsInt() : 0;
        age = o.has("age") ? o.get("age").getAsInt() : 0;
        at = o.has("at") ? BlockPos.of(o.get("at").getAsLong()) : null;
    }
}
