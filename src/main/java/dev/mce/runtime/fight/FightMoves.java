package dev.mce.runtime.fight;

import dev.mce.data.model.Fight;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/** What the character of a fight does: comes near, shows a blow, does it, is tired after it. */
final class FightMoves {
    private static final double NEAR = 3.2;
    private static final int FLY = 10, RUN = 9, RING = 26, TIRED = 26;
    private static final float WAVE = 12;
    /** Ticks for a step back. */
    private static final int ROOM = 24;

    /** A blow on its way: it comes in {@code left} ticks, a ring then runs on. */
    private static final class Coming {
        final Zone zone;
        final Set<UUID> done = new HashSet<>();
        int left;

        Coming(Zone zone, int left) {
            this.zone = zone;
            this.left = left;
        }
    }

    private final FightRun run;
    private final List<Coming> coming = new ArrayList<>();
    private final List<Entity> helpers = new ArrayList<>();
    private Fight.Move now, last;
    private int age, pause, tired, repath;
    /** For so long the player has been too near for every move there is. */
    private int crowded;

    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;

    FightMoves(FightRun run) {
        this.run = run;
    }

    boolean tired() {
        return tired > 0;
    }

    void rest(int ticks) {
        pause = ticks;
    }

    void stop() {
        if (now != null || !coming.isEmpty()) run.send(FightPayloads.Mark.NONE);
        now = null;
        tired = crowded = 0;
        coming.clear();
        helpers.forEach(Entity::discard);
        helpers.clear();
        run.npc().getNavigation().stop();
    }

    /** Beaten back: what was coming does not come. */
    void tire() {
        stop();
        tired = TIRED + 14;
        run.npc().playAnimation(ResourceLocation.fromNamespaceAndPath("mce", "boss_tired"), true, 1);
    }

    void back(Vec3 home) {
        NpcEntity npc = run.npc();
        if (npc.distanceToSqr(home) > 2 && npc.getNavigation().isDone())
            npc.getNavigation().moveTo(home.x, home.y, home.z, run.what.speed());
    }

    void tick(ServerLevel in, List<ServerPlayer> near) {
        NpcEntity npc = run.npc();
        ServerPlayer at = near.stream()
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(npc)))
                .orElseThrow();
        comes(near);
        if (now != null) {
            going(in, near, at);
            return;
        }
        if (tired > 0) {
            if (--tired == 0) npc.stopAnimation();
            return;
        }
        face(at.position(), 14);
        double far = Math.sqrt(npc.distanceToSqr(at));
        if (far > 2.4 && --repath <= 0) {
            npc.getNavigation().moveTo(at, run.what.speed());
            repath = 8;
        } else if (far <= 2.4 && crowded == 0) npc.getNavigation().stop();
        if (pause > 0) pause--;
        else choose(in.random, far, at);
    }

    private void choose(RandomSource random, double far, ServerPlayer at) {
        List<Fight.Move> can = new ArrayList<>(
                run.phase().moves().stream().filter(m -> fits(m.kind(), far)).toList());
        if (can.size() > 1) can.remove(last);
        if (can.isEmpty() && far <= 3) can = room(at);
        if (can.isEmpty()) return; // comes nearer first
        crowded = 0;
        begin(can.get(random.nextInt(can.size())), at, random);
    }

    /** Leaps and charges need some way: the character steps back for it, and with a wall behind does it from where it is. */
    private List<Fight.Move> room(ServerPlayer at) {
        List<Fight.Move> far = run.phase().moves().stream().filter(m -> fits(m.kind(), 4)).toList();
        if (far.isEmpty() || crowded++ >= ROOM) return far;
        NpcEntity npc = run.npc();
        Vec3 away = npc.position().subtract(at.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 0.01) away = npc.getLookAngle().multiply(-1, 0, -1);
        Vec3 to = npc.position().add(away.normalize().scale(4));
        if (crowded % 8 == 1) npc.getNavigation().moveTo(to.x, to.y, to.z, run.what.speed());
        return List.of();
    }

    private boolean fits(Fight.Blow b, double far) {
        return switch (b) {
            case STRIKE, SPIN -> far < NEAR;
            case CHARGE, LEAP -> far > 2.5;
            case CALL -> helpers.stream().noneMatch(Entity::isAlive);
            default -> true;
        };
    }

    private void begin(Fight.Move m, ServerPlayer at, RandomSource random) {
        NpcEntity npc = run.npc();
        npc.getNavigation().stop();
        now = last = m;
        age = 0;
        from = npc.position();
        to = ground(at);
        face(to, 180);
        int ready = m.readyTicks();
        float yaw = npc.getYRot();
        switch (m.kind()) {
            case STRIKE -> show(new Zone(Zone.Shape.ARC, from, yaw, 3.8f, 0), ready);
            case SPIN -> show(Zone.disc(from, 4), ready);
            case LEAP -> show(Zone.disc(to, 3), ready);
            case CHARGE -> {
                float length = (float) Mth.clamp(from.distanceTo(to) + 3, 6, 14);
                show(new Zone(Zone.Shape.LANE, from, yaw, 1.3f, length), ready);
                to = from.add(Vec3.directionFromRotation(0, yaw).scale(length));
            }
            case RAIN -> {
                for (int i = 0; i < m.count(); i++) {
                    double a = random.nextDouble() * Mth.TWO_PI, r = i == 0 ? 0 : 2 + random.nextDouble() * 5;
                    show(Zone.disc(to.add(Math.cos(a) * r, 0, Math.sin(a) * r), 2), ready + i * 5);
                }
            }
            case WAVE, CALL -> {}
        }
        String usual = "boss_" + m.kind().id;
        int length = 20; // every one of ours reaches the blow at this tick
        npc.playAnimation(
                m.anim().orElse(ResourceLocation.fromNamespaceAndPath("mce", usual)), false, length / (double) ready);
        sound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f);
    }

    /** The feet of the player, or the ground under them when they jump. */
    private static Vec3 ground(ServerPlayer p) {
        BlockPos.MutableBlockPos b = p.blockPosition().mutable();
        for (int i = 0;
                i < 4
                        && p.level()
                                .getBlockState(b.below())
                                .getCollisionShape(p.level(), b.below())
                                .isEmpty();
                i++) b.move(0, -1, 0);
        return new Vec3(p.getX(), p.onGround() ? p.getY() : b.getY(), p.getZ());
    }

    private void show(Zone z, int ticks) {
        coming.add(new Coming(z, ticks));
        run.send(new FightPayloads.Mark(z, ticks));
    }

    private void going(ServerLevel in, List<ServerPlayer> near, ServerPlayer at) {
        NpcEntity npc = run.npc();
        int ready = now.readyTicks();
        age++;
        Fight.Blow kind = now.kind();
        if (kind == Fight.Blow.LEAP && age > ready - FLY) {
            float t = Mth.clamp((age - ready + FLY) / (float) FLY, 0, 1);
            Vec3 way = to.subtract(from), short1 = way.scale(Math.max(0, 1 - 1.4 / Math.max(0.1, way.length())));
            Vec3 on = from.add(short1.scale(t));
            put(npc, on.add(0, 4 * t * (1 - t) * 2.6, 0));
        }
        if (kind == Fight.Blow.CHARGE && age > ready) {
            Vec3 way = to.subtract(from).scale(1.0 / RUN);
            npc.setDeltaMovement(way);
            npc.move(MoverType.SELF, way.add(0, -0.3, 0));
        }
        if (age == ready) {
            switch (kind) {
                case WAVE -> {
                    Zone ring = new Zone(Zone.Shape.RING, from, 0, WAVE, 0);
                    coming.add(new Coming(ring, 0));
                    run.send(new FightPayloads.Mark(ring, RING));
                    run.effect(now.effect(), "dust", from, 1.6);
                    sound(SoundEvents.GENERIC_EXPLODE.value(), 0.6f);
                }
                case CALL -> call(in, at);
                default -> {}
            }
        }
        if (age < ready + (kind == Fight.Blow.CHARGE ? RUN : 4)) return;
        boolean heavy = kind != Fight.Blow.STRIKE && kind != Fight.Blow.CALL;
        now = null;
        pause = run.phase().pause();
        if (!heavy) return;
        tired = TIRED;
        npc.playAnimation(ResourceLocation.fromNamespaceAndPath("mce", "boss_tired"), true, 1);
    }

    private static void put(NpcEntity npc, Vec3 to) {
        npc.setPos(to);
        npc.setDeltaMovement(Vec3.ZERO);
        npc.resetFallDistance();
    }

    /** Blows whose time has come. */
    private void comes(List<ServerPlayer> near) {
        for (Coming c : List.copyOf(coming)) {
            c.left--;
            if (c.left > 0) continue;
            boolean ring = c.zone.shape() == Zone.Shape.RING, lane = c.zone.shape() == Zone.Shape.LANE;
            float power = last == null ? 1 : last.power();
            if (lane) { // hits where the character is by now
                run.strike(Zone.disc(run.npc().position(), 1.7), 0, power, near, c.done);
                if (c.left == 0) sound(SoundEvents.RAVAGER_STEP, 0.7f);
            } else {
                run.strike(c.zone, ring ? -c.left / (float) RING : 0, power, near, c.done);
                if (!ring) landed(c.zone);
            }
            if (c.left <= (ring ? -RING : lane ? -RUN : 0)) coming.remove(c);
        }
    }

    private void landed(Zone z) {
        boolean arc = z.shape() == Zone.Shape.ARC;
        Vec3 at = arc ? z.pos().add(Vec3.directionFromRotation(0, z.yaw()).scale(1.8)) : z.pos();
        var own = last == null ? java.util.Optional.<ResourceLocation>empty() : last.effect();
        run.effect(own, last != null && last.kind() == Fight.Blow.RAIN ? "explosion" : "dust", at, arc ? 0.7 : 1);
        sound(arc ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.GENERIC_EXPLODE.value(), arc ? 0.8f : 1.1f);
    }

    private void call(ServerLevel in, ServerPlayer at) {
        var type = BuiltInRegistries.ENTITY_TYPE.get(now.entity());
        for (int i = 0; i < now.count(); i++) {
            double a = Mth.TWO_PI * i / now.count();
            Vec3 where = from.add(Math.cos(a) * 3, 0.2, Math.sin(a) * 3);
            Entity e = type.create(in);
            if (e == null) return;
            e.moveTo(where.x, where.y, where.z, (float) Math.toDegrees(a), 0);
            if (e instanceof Mob m) {
                m.finalizeSpawn(in, in.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.EVENT, null);
                m.setTarget(at);
            }
            in.addFreshEntity(e);
            helpers.add(e);
            run.effect(now.effect(), "smoke", where, 0.7);
        }
        sound(SoundEvents.EVOKER_PREPARE_SUMMON, 0.9f);
    }

    private void face(Vec3 at, float most) {
        NpcEntity npc = run.npc();
        double x = at.x - npc.getX(), z = at.z - npc.getZ();
        if (x * x + z * z < 0.01) return;
        float yaw = (float) Math.toDegrees(Mth.atan2(-x, z));
        yaw = Mth.approachDegrees(npc.getYRot(), yaw, most);
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
    }

    private void sound(SoundEvent s, float pitch) {
        run.npc().level().playSound(null, run.npc().blockPosition(), s, SoundSource.HOSTILE, 1, pitch);
    }
}
