package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.model.Chase;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** One chase: where the thing behind is, what it does to the world, who is caught. */
final class ChaseRun {
    private static final int UP = 5, DOWN = 4, LATE = 14, FALLING = 5, TOO_LATE = 5, CRACKS = 6, TAKEN = 26;
    /** So near it is felt at all, so far away it hurries, so near it lets the player live a little longer. */
    private static final double FELT = 14, FAR = 15, KIND = 4;

    private record Due(int tick, BlockPos pos) {}

    final Chase what;
    final String where;

    private ServerLevel level;
    private Way way;
    private double front, along, done;
    private int age, grace, late, taken;
    private boolean died;
    private NpcEntity npc;
    private final List<Due> due = new ArrayList<>();
    private final Set<BlockPos> changed = new HashSet<>(), cracked = new HashSet<>(), dark = new HashSet<>();

    ChaseRun(Chase what, String where) {
        this.what = what;
        this.where = where;
    }

    /** False when the player has come to the end of the way. */
    boolean tick(ServerPlayer p) {
        if (p.isDeadOrDying()) {
            died = true;
            return true;
        }
        if (MceServices.get().npcs().busy(p.getUUID())) return true;
        if (way == null && !begin(p)) return true;
        if (died || p.level() != level) {
            again(p);
            return true;
        }
        age++;
        if (taken > 0) {
            p.resetFallDistance();
            p.clearFire();
            if (--taken == 0) again(p);
            return true;
        }
        breaks();
        Way.Beside at = way.beside(p.position(), Math.max(0, along - 6), along + 12);
        along = at.along();
        if (way.length() - along < 1.5 && at.off() < 4) return false;
        if (grace > 0) {
            grace--;
            feel(p, 0);
            return true;
        }
        double gap = along - front;
        front += what.speed() / 20 * (gap > FAR ? 1.6 : gap < KIND ? 0.85 : 1);
        for (; done < front; done += 0.5) reach(done);
        lead();
        if (age % 4 == 0 && (what.kind() == Chase.Kind.COLLAPSE || what.kind() == Chase.Kind.FIRE)) cracks();
        late = gap < 0 || p.getY() < way.point(along).y - 7 ? late + 1 : 0;
        if (late > TOO_LATE) { // it is over the player for a moment before all begins again
            taken = TAKEN;
            send(p, 1, true);
            level.playSound(null, p.blockPosition(), caughtSound(), SoundSource.HOSTILE, 1, 0.7f);
            return true;
        }
        feel(p, 1 - Math.max(0, gap) / FELT);
        return true;
    }

    /** The way is known once the player is there: without an anchor it begins where they stand. */
    private boolean begin(ServerPlayer p) {
        if (what.npc().isPresent() && !Guests.may(p)) return false;
        List<Vec3> points = new ArrayList<>();
        for (V3 v : what.path()) {
            Optional<Travel.Spot> s = Travel.spot(p, v, what.anchor());
            if (s.isEmpty()) return false;
            level = s.get().level();
            points.add(s.get().pos());
        }
        way = Way.of(points);
        what.npc().ifPresent(id -> {
            NpcEntity n = MceServices.get()
                    .npcs()
                    .find(p, id, 64)
                    .orElseGet(() -> Guests.at(level, id, way.points().get(0), 0));
            npc = n;
            MceServices.get().progress().world().leaves(n);
            n.setFighting(true);
        });
        begins();
        return true;
    }

    private void begins() {
        grace = what.grace();
        front = done = -3;
        along = late = taken = 0;
        died = false;
        due.clear();
        if (npc != null) {
            Vec3 at = way.points().get(0).subtract(way.ahead(0).scale(3));
            npc.teleportTo(at.x, at.y, at.z);
        }
    }

    /** Caught: the world is as it was and the player stands at the start. */
    private void again(ServerPlayer p) {
        var world = MceServices.get().progress().world();
        world.undo(level, changed);
        for (BlockPos pos : dark) world.lamp(level, pos, where, false);
        whole();
        changed.clear();
        dark.clear();
        begins();
        Vec3 at = way.points().get(0), ahead = way.ahead(0);
        float yaw = (float) Math.toDegrees(Mth.atan2(-ahead.x, ahead.z));
        p.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.clearFire();
        send(p, 0, false);
        Actions.run(p, what.caught(), where);
    }

    void end(ServerPlayer p) {
        if (npc != null) {
            npc.setFighting(false);
            npc.setHome(npc.position());
            Guests.leave(npc);
        }
        if (level != null) whole();
        MceNetwork.send(
                p, new FightPayloads.Chased(false, 0, what.kind(), Optional.empty(), p.position(), 0, 0, false));
    }

    private void feel(ServerPlayer p, double near) {
        if (age % 3 == 0) send(p, near, false);
    }

    private void send(ServerPlayer p, double near, boolean gone) {
        Vec3 next = way.points().get(way.points().size() - 1);
        for (int i = 0; i < way.points().size(); i++)
            if (way.at()[i] > along + 3) {
                next = way.points().get(i);
                break;
            }
        Vec3 ahead = way.ahead(Math.max(0, front));
        MceNetwork.send(
                p,
                new FightPayloads.Chased(
                        true,
                        (float) Mth.clamp(near, 0, 1),
                        what.kind(),
                        Optional.of(next),
                        front < 0 ? way.point(0).add(way.ahead(0).scale(front)) : way.point(front),
                        (float) Math.toDegrees(Mth.atan2(-ahead.x, ahead.z)),
                        (float) what.width(),
                        gone));
    }

    // --- what it does ---

    private net.minecraft.sounds.SoundEvent caughtSound() {
        return switch (what.kind()) {
            case COLLAPSE -> SoundEvents.DEEPSLATE_BREAK;
            case FIRE -> SoundEvents.BLAZE_SHOOT;
            default -> SoundEvents.WARDEN_ROAR;
        };
    }

    /** The ground shows cracks before it comes; the nearer, the deeper. */
    private void cracks() {
        for (double s = Math.max(0, front); s < Math.min(front + CRACKS, way.length()); s += 0.5) {
            Vec3 at = way.point(s), ahead = way.ahead(s), side = new Vec3(-ahead.z, 0, ahead.x);
            for (double x = -what.width(); x <= what.width(); x += 0.5) {
                BlockPos mid = BlockPos.containing(at.add(side.scale(x)));
                for (int y = 1; y >= -3; y--) {
                    BlockPos pos = mid.above(y);
                    BlockState b = level.getBlockState(pos);
                    if (b.getCollisionShape(level, pos).isEmpty()) continue;
                    int own = (pos.hashCode() * 31 >>> 4) % 5; // each block for itself
                    int deep = (int) Math.round((1 - (s - front) / CRACKS) * 11) - own;
                    if (deep < 0 || !firm(b, pos)) break;
                    level.destroyBlockProgress(crack(pos), pos, Math.min(9, deep));
                    cracked.add(pos);
                    break;
                }
            }
        }
    }

    /** Cracks belong to somebody who digs; nobody has a number below zero. */
    private static int crack(BlockPos pos) {
        return -1 - (pos.hashCode() & 0x3FFFFFFF);
    }

    private void whole() {
        for (BlockPos pos : cracked) level.destroyBlockProgress(crack(pos), pos, -1);
        cracked.clear();
    }

    /** Lights go out where the darkness has come. */
    private void lights(Vec3 at, Vec3 side) {
        for (double x = -what.width() - 3; x <= what.width() + 3; x++)
            for (int y = -1; y <= UP; y++) {
                BlockPos pos = BlockPos.containing(at.add(side.scale(x)).add(0, y, 0));
                BlockState s = level.getBlockState(pos);
                if (s.getLightEmission(level, pos) == 0 || !s.getFluidState().isEmpty()) continue;
                if (s.hasProperty(BlockStateProperties.LIT))
                    change(
                            pos,
                            () -> level.setBlock(
                                    pos, s.setValue(BlockStateProperties.LIT, false), Block.UPDATE_CLIENTS));
                else if (dark.add(pos))
                    MceServices.get().progress().world().lamp(level, pos, where, true);
                else continue;
                level.playSound(null, pos, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1, 0.7f);
            }
    }

    /** The character runs right before the rest of it. */
    private void lead() {
        if (npc == null || npc.isRemoved()) return;
        Vec3 at = way.point(Math.max(0, front + 0.5)), ahead = way.ahead(front);
        float yaw = (float) Math.toDegrees(Mth.atan2(-ahead.x, ahead.z));
        npc.setPos(at);
        npc.setDeltaMovement(Vec3.ZERO);
        npc.resetFallDistance();
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
    }

    private void reach(double s) {
        Vec3 at = way.point(s), ahead = way.ahead(s), side = new Vec3(-ahead.z, 0, ahead.x);
        RandomSource r = level.random;
        if (what.kind() == Chase.Kind.DARK) {
            lights(at, side);
        } else if (what.kind() != Chase.Kind.NOBODY) {
            for (double x = -what.width(); x <= what.width(); x += 0.5) {
                if (Math.abs(x) > what.width() - 1.2 && r.nextInt(3) == 0) continue; // a ragged edge
                BlockPos mid = BlockPos.containing(at.add(side.scale(x)));
                if (what.kind() == Chase.Kind.FIRE) burn(mid, r);
                else for (int y = -DOWN; y <= UP; y++) later(mid.above(y), r.nextInt(LATE));
            }
        }
        if (what.kind() == Chase.Kind.COLLAPSE && s % 1 == 0)
            effect("dust", at.add(side.scale((r.nextDouble() * 2 - 1) * what.width())), 1.5);
        if (s % 2 == 0) sound(at, r);
    }

    private void sound(Vec3 at, RandomSource r) {
        var s = switch (what.kind()) {
            case COLLAPSE -> SoundEvents.GENERIC_EXPLODE.value();
            case FIRE -> SoundEvents.FIRECHARGE_USE;
            default -> SoundEvents.WARDEN_STEP;
        };
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.BLOCKS, 1.4f, 0.5f + r.nextFloat() * 0.3f);
    }

    private void effect(String name, Vec3 at, double scale) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mce", name);
        var all = MceServices.get().effects();
        if (all.exists(id)) all.at(level, id, at, 0, 40, scale);
    }

    private void later(BlockPos pos, int ticks) {
        if (firm(level.getBlockState(pos), pos)) due.add(new Due(age + ticks, pos));
    }

    private boolean firm(BlockState s, BlockPos pos) {
        return !s.isAir() && s.getDestroySpeed(level, pos) >= 0;
    }

    private void breaks() {
        if (due.isEmpty()) return;
        int falling = 0;
        for (Due d : List.copyOf(due)) {
            if (d.tick > age) continue;
            due.remove(d);
            BlockState s = level.getBlockState(d.pos);
            if (!firm(s, d.pos)) continue;
            if (cracked.remove(d.pos)) level.destroyBlockProgress(crack(d.pos), d.pos, -1);
            boolean seen = level.getBlockState(d.pos.above()).isAir() && falling++ < FALLING;
            change(d.pos, () -> {
                if (seen && s.getFluidState().isEmpty())
                    FallingBlockEntity.fall(level, d.pos, s).disableDrop();
                else level.setBlock(d.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            });
        }
    }

    /** The upper side of the ground glows and burns. */
    private void burn(BlockPos mid, RandomSource r) {
        for (int y = 2; y >= -3; y--) {
            BlockPos pos = mid.above(y);
            BlockState s = level.getBlockState(pos);
            if (s.getCollisionShape(level, pos).isEmpty()) continue;
            if (s.is(Blocks.MAGMA_BLOCK) || !firm(s, pos)) return;
            if (cracked.remove(pos)) level.destroyBlockProgress(crack(pos), pos, -1);
            change(pos, () -> level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS));
            if (r.nextInt(5) == 0) effect("fire", Vec3.atBottomCenterOf(pos.above()), 1.2);
            return;
        }
    }

    private void change(BlockPos pos, Runnable how) {
        changed.add(pos.immutable());
        MceServices.get().progress().world().change(level, pos, where, how);
    }
}
