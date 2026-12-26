package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Grow;
import dev.mce.data.model.Reel;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.Travel;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** A moth with a memory (D130): it waits at its place, or flies on a few times before it lets itself be touched. */
public final class FindRun extends OwnRun<Grow.Find> {
    /** From how near it is touched, and from where it flies on; one the story has not put somewhere leaves in the end. */
    private static final double TOUCH = 2.3, SHY = 5, LOST = 48;

    private static final int LEAVES = 20 * 100;

    /** Those there are, by the colour of what they carry. */
    private static final Map<String, Integer> MOTHS =
            Map.of("courage", 0xFF8A3C, "kindness", 0x6FD08C, "loss", 0x6E9CFF, "wonder", 0xC98BFF, "work", 0xF2D35A);

    private NpcEntity moth;
    private int hops, age;
    private boolean caught;

    FindRun(Grow.Find what) {
        super(what);
        hops = what.hops();
    }

    private ResourceLocation looks(ServerPlayer p) {
        int c = GrowRun.color(p, what.kind());
        String best = MOTHS.containsKey(what.kind())
                ? what.kind()
                : MOTHS.entrySet().stream()
                        .min(Comparator.comparingDouble(e -> apart(e.getValue(), c)))
                        .orElseThrow()
                        .getKey();
        return ResourceLocation.fromNamespaceAndPath("mce", "memory_" + best);
    }

    private static double apart(int a, int b) {
        double sum = 0;
        for (int k = 0; k < 24; k += 8) sum += Math.pow((a >> k & 255) - (b >> k & 255), 2);
        return sum;
    }

    /** Free ground near a point, or null. */
    static Vec3 ground(ServerLevel level, Vec3 near, int far) {
        BlockPos.MutableBlockPos b = BlockPos.containing(near).above(far).mutable();
        for (int i = 0; i <= far * 2; i++, b.move(0, -1, 0)) {
            if (!level.isLoaded(b)) return null;
            boolean stands = !level.getBlockState(b.below())
                    .getCollisionShape(level, b.below())
                    .isEmpty();
            if (stands && air(level, b) && air(level, b.above()) && air(level, b.above(2)))
                return new Vec3(near.x, b.getY(), near.z);
        }
        return null;
    }

    private static boolean air(ServerLevel level, BlockPos b) {
        var s = level.getBlockState(b);
        return s.getCollisionShape(level, b).isEmpty() && s.getFluidState().isEmpty();
    }

    /** Somewhere in this direction, or null when there is no room. */
    static Vec3 ahead(ServerPlayer p, Vec3 from, Vec3 way, double least, double most) {
        var r = p.getRandom();
        for (int i = 0; i < 12; i++) {
            double turn = (r.nextDouble() - 0.5) * (1 + i * 0.25), far = least + (most - least) * r.nextDouble();
            Vec3 at = ground(p.serverLevel(), from.add(way.yRot((float) turn).scale(far)), 5);
            if (at != null) return at;
        }
        return null;
    }

    private boolean comes(ServerPlayer p) {
        Vec3 at;
        if (what.anchor().isPresent()) {
            var s = Travel.spot(p, V3.ZERO, what.anchor());
            if (s.isEmpty() || s.get().level() != p.level() || s.get().pos().distanceTo(p.position()) > 80)
                return false;
            at = s.get().pos();
        } else at = ahead(p, p.position(), p.getLookAngle().multiply(1, 0, 1).normalize(), 9, 15);
        if (at == null) return false;
        moth = MceServices.get().npcs().spawn(p.serverLevel(), looks(p), at, p.getYRot() + 180);
        moth.passing = p.getUUID();
        moth.setPos(at.add(0, 3.5, 0));
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 0.8f, 1.5f);
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (moth == null || moth.isRemoved()) {
            if (++age % 20 == 0) comes(p);
            return what.anchor().isPresent() || age < LEAVES;
        }
        if (moth.level() != p.level()) {
            away();
            return what.anchor().isPresent();
        }
        double far = moth.position().distanceTo(p.getEyePosition());
        boolean free = !p.isSpectator() && !busy(p);
        if (hops > 0 && far < SHY && free) {
            Vec3 way = moth.position().subtract(p.position()).multiply(1, 0, 1);
            Vec3 to = way.lengthSqr() < 0.01 ? null : ahead(p, moth.home(), way.normalize(), 8, 12);
            hops = to == null ? 0 : hops - 1;
            if (to == null) return true;
            moth.setHome(to);
            Vec3 on = to.subtract(moth.position());
            moth.setYHeadRot((float) Math.toDegrees(Math.atan2(-on.x, on.z)));
            p.playNotifySound(SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.AMBIENT, 1, 1.4f);
            age = 0;
            return true;
        }
        if (hops == 0 && far < TOUCH && free) return touched(p);
        if (what.anchor().isPresent()) return true;
        return ++age < LEAVES && far < LOST; // nobody has come after it
    }

    private boolean touched(ServerPlayer p) {
        caught = true;
        ServerLevel level = p.serverLevel();
        Vec3 at = moth.position();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.2, at.z, 18, 0.15, 0.15, 0.15, 0.25);
        level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.8f, 1.3f);
        var memory = new Reel.Moment(what.text(), Optional.empty(), 10, Optional.of(what.kind()), what.lasts());
        MceServices.get().progress().own(p, memory, where);
        return false;
    }

    private void away() {
        if (moth != null) moth.discard();
        moth = null;
    }

    @Override
    protected List<Action> over() {
        return caught ? what.then() : List.of();
    }

    @Override
    protected void end(ServerPlayer p) {
        away();
    }

    @Override
    protected void gone() {
        away();
    }
}
