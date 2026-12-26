package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.Journey;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.StoryWorld;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A story puts characters somewhere at once or takes them away (D169); all of it is undone when it begins anew. */
public final class Stands {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Stands");
    private static final double NEAR = 96, SEEN = 48;

    /** To the right of the player and ahead, for those who come along: in twos, never in the middle of the view. */
    private static final double[][] BESIDE = {
        {1.9, 2.7}, {-2.1, 3.0}, {3.5, 3.5}, {-3.7, 3.2}, {2.7, 5.0}, {-2.9, 5.2}, {4.9, 4.4}, {-5.1, 4.1}
    };

    private Stands() {}

    public record Place(ServerLevel level, Vec3 at, float yaw) {}

    /** The action by itself, in the light; wherever they are and wherever they have to be. */
    public static void run(ServerPlayer p, Journey.Stand s, String where) {
        run(p, s, where, () -> {});
    }

    public static void run(ServerPlayer p, Journey.Stand s, String where, Runnable then) {
        MceServices.get().npcs().reach().then(needs(p, s), () -> {
            if (p.hasDisconnected()) return;
            now(p, s, where);
            then.run();
        });
    }

    /** What has to be loaded for it: where they are and where they come to. */
    public static List<Reach.Spot> needs(ServerPlayer p, Journey.Stand s) {
        List<Reach.Spot> out = new ArrayList<>();
        if (s.how() != Journey.How.MORE && near(p, s.npc()) == null)
            NpcPlaces.far(p, s.npc()).ifPresent(f -> out.add(new Reach.Spot(f.level(), f.at())));
        if (s.how() != Journey.How.AWAY && s.placed())
            place(p, s).ifPresent(to -> out.add(new Reach.Spot(to.level, to.at)));
        return out;
    }

    private static void now(ServerPlayer p, Journey.Stand s, String where) {
        if (s.how() == Journey.How.AWAY) {
            away(p, s.npc(), where, true);
            return;
        }
        Optional<Place> to = s.placed() ? place(p, s) : Optional.of(before(p));
        if (to.isEmpty()) LOGGER.warn("Place {} is not set in this world; {}", s.anchor().orElse(""), where);
        else put(p, s, to.get(), where, true);
    }

    private static Place before(ServerPlayer p) {
        Vec3 at = Guests.place(p, 2.5);
        return new Place(p.serverLevel(), at, Guests.look(at, p.position()));
    }

    /** Where the author wants them; empty while the place is not there. */
    public static Optional<Place> place(ServerPlayer p, Journey.Stand s) {
        return Travel.spot(p, s.pos().orElse(V3.ZERO), s.anchor()).map(spot -> {
            Float zero = s.anchor()
                    .flatMap(AnchorStore.get(p.server)::find)
                    .map(AnchorStore.Anchor::yaw)
                    .orElse(null);
            boolean near = p.level() == spot.level() && p.position().distanceTo(spot.pos()) < SEEN;
            float yaw = s.turn().isPresent()
                    ? (zero == null ? 0 : zero) + s.turn().get().floatValue()
                    : near && p.position().distanceTo(spot.pos()) > 0.5
                            ? Guests.look(spot.pos(), p.position())
                            : zero == null ? p.getYRot() : zero;
            return new Place(
                    spot.level(), s.anchor().isPresent() ? spot.pos() : floor(spot.level(), spot.pos()), yaw);
        });
    }

    /** Where one can stand there; a place some steps away in the hills is over or under where one is now. */
    public static Vec3 floor(ServerLevel level, Vec3 at) {
        if (!level.isLoaded(BlockPos.containing(at))) return at;
        Vec3 near = Guests.ground(level, at);
        if (near != null) return near;
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
        return top <= level.getMinBuildHeight() ? at : new Vec3(at.x, top, at.z);
    }

    /** Room beside somebody who stands at {@code at}; they look where that one looks, each a little otherwise. */
    public static List<Place> beside(ServerLevel level, Vec3 at, float yaw, int many) {
        List<Place> out = new ArrayList<>();
        Vec3 ahead = Vec3.directionFromRotation(0, yaw), right = Vec3.directionFromRotation(0, yaw + 90);
        for (int k = 0; out.size() < many; k++) {
            double[] b = BESIDE[k % BESIDE.length];
            double back = k / BESIDE.length * 4.2; // more of them stand behind
            Vec3 best = null;
            for (double near : new double[] {1, 0.7, 0.45}) {
                Vec3 to = at.add(right.scale(b[0] * near)).add(ahead.scale((b[1] - back) * near));
                best = Guests.ground(level, to);
                if (best != null && sees(level, at, best)) break;
                best = null;
            }
            if (best == null && k < BESIDE.length * 3) continue;
            Vec3 stands = best == null ? at : best;
            float to = Guests.look(stands, at.add(ahead.scale(9)));
            out.add(new Place(level, stands, to + (k * 37 % 17 - 8)));
        }
        return out;
    }

    /** No wall between them. */
    private static boolean sees(ServerLevel level, Vec3 a, Vec3 b) {
        Vec3 from = a.add(0, 1.4, 0), way = b.add(0, 1.4, 0).subtract(from);
        int n = Mth.ceil(way.length() * 3);
        for (int i = 1; i <= n; i++) {
            var pos = BlockPos.containing(from.add(way.scale(i / (double) n)));
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return false;
        }
        return true;
    }

    /**
     * @param seen it happens before the eyes of somebody
     * @return who stands there now
     */
    public static NpcEntity put(ServerPlayer p, Journey.Stand s, Place to, String where, boolean seen) {
        StoryWorld world = MceServices.get().progress().world();
        NpcEntity npc = s.how() == Journey.How.HERE ? nearest(p, s.npc()) : null;
        if (npc != null && npc.level() == to.level) {
            world.leaves(npc);
            if (seen) puff(npc);
            move(npc, to);
        } else {
            if (s.how() == Journey.How.HERE) away(p, s.npc(), where, seen);
            npc = MceServices.get().npcs().spawn(to.level, s.npc(), to.at, to.yaw);
            world.lies(npc, where);
        }
        if (seen) puff(npc);
        if (s.anim().isPresent()) npc.playAnimation(s.anim().get(), true, 1);
        return npc;
    }

    /** The one near the player, or whoever is loaded anywhere else. */
    private static NpcEntity nearest(ServerPlayer p, ResourceLocation id) {
        NpcEntity near = near(p, id);
        if (near != null) return near;
        return NpcPlaces.far(p, id)
                .map(f -> f.level().getEntity(f.who()) instanceof NpcEntity npc && !npc.sceneActor() ? npc : null)
                .orElse(null);
    }

    private static NpcEntity near(ServerPlayer p, ResourceLocation id) {
        return MceServices.get().npcs().find(p, id, NEAR).orElse(null);
    }

    private static void move(NpcEntity npc, Place to) {
        npc.motion().cancelLead();
        npc.stopRiding();
        npc.getNavigation().stop();
        npc.stopAnimation();
        npc.setDeltaMovement(Vec3.ZERO);
        npc.setHome(to.at);
        Vec3 was = npc.position();
        npc.moveTo(to.at.x, to.at.y, to.at.z, to.yaw, 0);
        Reach.moved(npc, was);
        npc.setYHeadRot(to.yaw);
        npc.setYBodyRot(to.yaw);
    }

    /** Leaves the world; also one who stands where nobody is now. */
    public static void away(ServerPlayer p, ResourceLocation id, String where, boolean seen) {
        StoryWorld world = MceServices.get().progress().world();
        NpcEntity npc = nearest(p, id);
        if (npc != null) {
            if (seen) puff(npc);
            world.goes(npc.getUUID(), id, npc.level().dimension(), npc.home(), npc.getYRot(), where);
            npc.discard();
            return;
        }
        NpcPlaces places = NpcPlaces.get(p.server);
        places.nearest(p, id)
                .ifPresent(who ->
                        places.take(p.server, who, (in, at) -> world.goes(who, id, in, at, 0, where)));
    }

    /** It does not simply vanish before the eyes of a player. */
    private static void puff(NpcEntity npc) {
        if (!(npc.level() instanceof ServerLevel level)) return;
        double high = npc.getBbHeight();
        level.sendParticles(
                ParticleTypes.POOF, npc.getX(), npc.getY() + high / 2, npc.getZ(), 14, 0.25, high / 4, 0.25, 0.02);
    }
}
