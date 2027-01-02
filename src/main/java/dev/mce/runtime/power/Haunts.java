package dev.mce.runtime.power;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Haunt;
import dev.mce.data.model.Haunt.Deed;
import dev.mce.data.model.Horror;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What happens by itself in a place that is not at rest (D284). */
final class Haunts {
    private static final List<ResourceLocation> USUAL = List.of("book", "glass_bottle", "candle", "bowl", "flower_pot").stream().map(ResourceLocation::withDefaultNamespace).toList();
    /** Blocks a tick something flies, and how hard it falls. */
    static final double PACE = 0.55;

    /** Such a place as it is now. */
    static final class Now {
        int next = 30, done;
        final List<Later> later = new ArrayList<>();
        /** Pictures that hang askew (1) or have fallen (2). */
        final Map<Integer, Integer> pictures = new HashMap<>();
        /** Lids that stand open. */
        final Set<BlockPos> lids = new HashSet<>();
        Deed last;
    }

    private static final class Later {
        int in;
        final Runnable does;

        Later(int in, Runnable does) {
            this.in = in;
            this.does = does;
        }
    }

    private Haunts() {}

    static Now now(OpenPower o) {
        if (!(o.state instanceof Now)) o.state = new Now();
        return (Now) o.state;
    }

    static void tick(ServerLevel level, OpenPower o, Haunt h) {
        Now now = now(o);
        for (Later l : List.copyOf(now.later)) if (--l.in <= 0) {
            now.later.remove(l);
            l.does.run();
        }
        if (o.gone >= 0) return;
        List<ServerPlayer> near = level.players().stream().filter(p -> p.isAlive() && !p.isSpectator() && p.position().distanceTo(o.at) < h.radius() + 3).toList();
        boolean once = h.every() == 0;
        if (once && now.done >= h.deeds().size() && now.later.isEmpty()) {
            Powers.over(level.getServer(), o);
            return;
        }
        if (near.isEmpty() || now.next-- > 0) return;
        ServerPlayer p = near.get(level.random.nextInt(near.size()));
        List<Deed> may = new ArrayList<>(once ? now.done < h.deeds().size() ? List.of(h.deeds().get(now.done)) : List.of() : h.deeds());
        Collections.shuffle(may, new java.util.Random(level.random.nextLong()));
        if (may.size() > 1 && may.getFirst() == now.last) Collections.rotate(may, -1); // not the same twice
        for (Deed d : may) {
            if (!does(level, o, h, now, d, p)) continue;
            now.last = d;
            break;
        }
        now.done++;
        // in the end four times as often as in the beginning
        double every = once ? 2.5 : h.every() * (h.grows() ? Math.max(0.25, Math.pow(0.9, now.done)) : 1);
        now.next = (int) Math.max(10, every * 20 * (once ? 1 : 0.6 + 0.8 * level.random.nextDouble()));
    }

    /** At once, by what the story or a test asks for; false when there is nothing for it here. */
    private static boolean does(ServerLevel level, OpenPower o, Haunt h, Now now, Deed d, ServerPlayer p) {
        return switch (d) {
            case DOORS -> door(level, o, h, now);
            case CHESTS -> lid(level, o, h, now);
            case PICTURES -> picture(level, o, h, now);
            case THINGS -> thing(level, o, h, now, p);
            case LAMPS -> {
                Actions.run(p, List.of(new Horror.Lights(true, "haunt_" + o.id, Horror.Way.FLICKER, Optional.empty(), Optional.empty(), h.radius(), 1.2, 0.5, List.of())), o.where);
                yield true;
            }
            case KNOCKS -> knocks(level, now, p);
            case STEPS -> steps(level, now, p);
            case WHISPERS -> {
                Vec3 at = p.getEyePosition().subtract(p.getLookAngle().multiply(1, 0, 1).normalize().scale(1.6));
                String whisper = "fear_whisper_" + (1 + level.random.nextInt(3));
                sound(level, at, SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("mce", whisper)), 0.8f, 1);
                yield true;
            }
        };
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, float loud, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.AMBIENT, loud, pitch);
    }

    private static List<BlockPos> blocks(ServerLevel level, OpenPower o, Haunt h, java.util.function.Predicate<BlockState> which) {
        int r = (int) Math.ceil(h.radius()), up = Math.min(r, 8);
        BlockPos m = BlockPos.containing(o.at);
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos b : BlockPos.betweenClosed(m.offset(-r, -up, -r), m.offset(r, up, r)))
            if (level.isLoaded(b) && b.getCenter().distanceTo(o.at) <= h.radius() && which.test(level.getBlockState(b))) out.add(b.immutable());
        return out;
    }

    private static <A> A any(List<A> all, RandomSource r) {
        return all.get(r.nextInt(all.size()));
    }

    // --- doors and lids ---

    private static boolean door(ServerLevel level, OpenPower o, Haunt h, Now now) {
        List<BlockPos> all = blocks(level, o, h, s -> s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER || s.getBlock() instanceof TrapDoorBlock || s.getBlock() instanceof FenceGateBlock);
        if (all.isEmpty()) return false;
        BlockPos at = any(all, level.random);
        boolean open = level.getBlockState(at).getValue(BlockStateProperties.OPEN);
        if (open) {
            shuts(level, o, at);
            return true;
        }
        // it opens slowly with a creak; then it slams
        turn(level, o, at, true);
        sound(level, at.getCenter(), SoundEvents.WOODEN_DOOR_OPEN, 1, 0.5f);
        if (level.random.nextInt(3) > 0) now.later.add(new Later(25 + level.random.nextInt(50), () -> shuts(level, o, at)));
        return true;
    }

    private static void shuts(ServerLevel level, OpenPower o, BlockPos at) {
        if (!turn(level, o, at, false)) return;
        sound(level, at.getCenter(), SoundEvents.WOODEN_DOOR_CLOSE, 2, 0.6f);
        sound(level, at.getCenter(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.7f, 0.5f);
    }

    private static boolean turn(ServerLevel level, OpenPower o, BlockPos at, boolean open) {
        BlockState s = level.getBlockState(at);
        if (!s.hasProperty(BlockStateProperties.OPEN) || s.getValue(BlockStateProperties.OPEN) == open) return false;
        // a door takes its other half with it
        MceServices.get().progress().world().change(level, at, o.where, () -> level.setBlock(at, s.setValue(BlockStateProperties.OPEN, open), 10));
        return true;
    }

    private static boolean lid(ServerLevel level, OpenPower o, Haunt h, Now now) {
        List<BlockPos> all = blocks(level, o, h, s -> s.getBlock() instanceof ChestBlock || s.getBlock() instanceof BarrelBlock);
        all.removeAll(now.lids);
        if (all.isEmpty()) return false;
        BlockPos at = any(all, level.random);
        now.lids.add(at);
        BlockState s = level.getBlockState(at);
        boolean barrel = s.getBlock() instanceof BarrelBlock;
        if (barrel) turn(level, o, at, true);
        else level.blockEvent(at, s.getBlock(), 1, 1);
        sound(level, at.getCenter(), barrel ? SoundEvents.BARREL_OPEN : SoundEvents.CHEST_OPEN, 0.9f, 0.7f);
        now.later.add(new Later(30 + level.random.nextInt(40), () -> {
            now.lids.remove(at);
            if (barrel) turn(level, o, at, false);
            else level.blockEvent(at, s.getBlock(), 1, 0);
            sound(level, at.getCenter(), barrel ? SoundEvents.BARREL_CLOSE : SoundEvents.CHEST_CLOSE, 1.4f, 0.6f);
        }));
        return true;
    }

    // --- pictures and things ---

    private static boolean picture(ServerLevel level, OpenPower o, Haunt h, Now now) {
        List<HangingEntity> all = level.getEntitiesOfClass(HangingEntity.class, AABB.ofSize(o.at, h.radius() * 2, h.radius() * 2, h.radius() * 2), e -> (e instanceof Painting || e instanceof ItemFrame) && e.getDirection().getAxis().isHorizontal() && now.pictures.getOrDefault(e.getId(), 0) < 2);
        if (all.isEmpty()) return false;
        HangingEntity e = any(all, level.random);
        int how = now.pictures.merge(e.getId(), 1, Integer::sum);
        JsonObject news = o.news();
        news.addProperty("picture", e.getId());
        news.addProperty("how", how);
        Powers.send(o, news);
        return true;
    }

    private static boolean thing(ServerLevel level, OpenPower o, Haunt h, Now now, ServerPlayer p) {
        Vec3 head = p.getEyePosition();
        List<BlockPos> from = new ArrayList<>();
        BlockPos m = BlockPos.containing(head);
        for (BlockPos b : BlockPos.betweenClosed(m.offset(-10, -2, -10), m.offset(10, 2, 10)))
            if (!level.getBlockState(b).isAir() && b.getCenter().distanceTo(o.at) <= h.radius()) from.add(b.immutable());
        Collections.shuffle(from, new java.util.Random(level.random.nextLong()));
        // out of shelves and from tables first
        from.sort(java.util.Comparator.comparingInt(b -> level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.BOOKSHELF) || level.getBlockEntity(b) != null ? 0 : 1));
        int tries = 0;
        for (BlockPos b : from) {
            double far = b.getCenter().distanceTo(head);
            if (far < 2.5 || far > 11 || Math.abs(b.getY() + 0.5 - head.y) > 2.2) continue;
            if (++tries > 60) return false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (!level.getBlockState(b.relative(d)).isAir()) continue;
                Vec3 at = b.getCenter().add(Vec3.atLowerCornerOf(d.getNormal()).scale(0.7));
                boolean meant = h.harm() > 0 && level.random.nextBoolean();
                Vec3 beside = new Vec3(-(head.z - at.z), 0, head.x - at.x).normalize().scale(level.random.nextBoolean() ? 0.9 : -0.9);
                Vec3 to = meant ? head.add(0, -0.4, 0) : head.add(beside);
                if (level.clip(new ClipContext(at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
                flies(level, o, h, now, p, at, to, meant);
                return true;
            }
        }
        return false;
    }

    private static void flies(ServerLevel level, OpenPower o, Haunt h, Now now, ServerPlayer p, Vec3 at, Vec3 to, boolean meant) {
        JsonObject news = o.news();
        news.addProperty("fly", any(h.things().isEmpty() ? USUAL : h.things(), level.random).toString());
        news.add("at", OpenPower.vec(at));
        news.add("to", OpenPower.vec(to));
        Powers.send(o, news);
        sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.7f);
        if (!meant) return;
        now.later.add(new Later((int) Math.ceil(at.distanceTo(to) / PACE), () -> {
            if (p.isAlive() && p.level() == level && p.getBoundingBox().inflate(0.35).contains(to)) p.hurt(level.damageSources().generic(), (float) h.harm());
        }));
    }

    // --- what is only heard ---

    private static boolean knocks(ServerLevel level, Now now, ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        double turn = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 8; i++, turn += Math.PI / 4) {
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(Math.cos(turn) * 9, -0.2, Math.sin(turn) * 9), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.MISS) continue;
            BlockState s = level.getBlockState(hit.getBlockPos());
            Vec3 at = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.05));
            int n = 3 + level.random.nextInt(2);
            for (int k = 0; k < n; k++) {
                float loud = 0.9f + 0.25f * k;
                now.later.add(new Later(1 + k * 9, () -> {
                    sound(level, at, s.getSoundType().getHitSound(), loud * 1.6f, 0.45f);
                    sound(level, at, SoundEvents.WOOD_HIT, loud, 0.5f);
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), at.x, at.y, at.z, 5, 0.1, 0.1, 0.1, 0);
                }));
            }
            return true;
        }
        return false;
    }

    /** Somebody walks over the ceiling, and dust falls; without a ceiling they walk behind the player. */
    private static boolean steps(ServerLevel level, Now now, ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        double turn = level.random.nextDouble() * Math.PI * 2;
        Vec3 way = new Vec3(Math.cos(turn), 0, Math.sin(turn));
        BlockHitResult roof = level.clip(new ClipContext(eye, eye.add(0, 9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        boolean above = roof.getType() != HitResult.Type.MISS;
        Vec3 behind = p.position().subtract(p.getLookAngle().multiply(1, 0, 1).normalize().scale(3));
        for (int i = 0; i < 8; i++) {
            Vec3 at = above ? roof.getLocation().add(way.scale((i - 3.5) * 1.1)) : behind.add(p.position().subtract(behind).scale(i * 0.08));
            now.later.add(new Later(1 + i * 8, () -> {
                BlockPos b = BlockPos.containing(at.x, at.y + (above ? 0.3 : -0.3), at.z);
                BlockState s = level.getBlockState(b);
                if (s.isAir()) return;
                sound(level, at, s.getSoundType().getStepSound(), above ? 1.5f : 0.7f, 0.65f);
                if (above) level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, s), at.x, at.y - 0.06, at.z, 4, 0.18, 0, 0.18, 0);
            }));
        }
        return true;
    }

    /** For whoever comes later: how the pictures hang. */
    static void state(OpenPower o, JsonObject to) {
        JsonArray a = new JsonArray();
        now(o).pictures.forEach((id, how) -> {
            a.add(id);
            a.add(how);
        });
        to.add("pictures", a);
    }

    /** All lids are shut when it is over. */
    static void end(ServerLevel level, OpenPower o) {
        if (!(o.state instanceof Now now)) return;
        List.copyOf(now.later).forEach(l -> l.does.run());
        now.later.clear();
    }
}
