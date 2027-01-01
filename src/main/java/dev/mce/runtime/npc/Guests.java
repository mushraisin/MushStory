package dev.mce.runtime.npc;

import dev.mce.MceServices;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Characters who come by themselves when a fight or a chase needs them and nobody has put them there (D80). */
public final class Guests {
    private static final String TAG = "mce_guest";

    private Guests() {}

    /** Stands before the player and looks at them. */
    public static NpcEntity before(ServerPlayer p, ResourceLocation id, double far) {
        return at(p.serverLevel(), id, place(p, far), p.getYRot() + 180);
    }

    /** Where somebody can stand before the player. */
    public static Vec3 place(ServerPlayer p, double far) {
        return place(p, far, 0);
    }

    /** The same, turned aside by {@code aside} degrees. */
    public static Vec3 place(ServerPlayer p, double far, float aside) {
        Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot() + aside);
        ServerLevel level = p.serverLevel();
        for (double d = far; d >= 2; d--) {
            Vec3 at = p.position().add(ahead.scale(d));
            Vec3 on = ground(level, at);
            if (on != null) return on;
        }
        return p.position();
    }

    /** The floor at this place or a little over or under it; null when nobody can stand there. */
    static Vec3 ground(ServerLevel level, Vec3 at) {
        for (int y : new int[] {0, 1, -1, 2, -2, 3, -3})
            if (stands(level, BlockPos.containing(at).above(y)))
                return new Vec3(at.x, y == 0 ? at.y : Math.floor(at.y) + y, at.z);
        return null;
    }

    /** Whether one may come by itself: where the land is still loading, the one who stands there is not seen yet. */
    public static boolean may(ServerPlayer p) {
        return Reach.there(p.serverLevel(), p.position());
    }

    public static NpcEntity at(ServerLevel level, ResourceLocation id, Vec3 pos, float yaw) {
        NpcEntity npc = MceServices.get().npcs().spawn(level, id, pos, yaw);
        npc.addTag(TAG);
        return npc;
    }

    private static boolean stands(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above())
                        .getCollisionShape(level, pos.above())
                        .isEmpty()
                && !level.getBlockState(pos.below())
                        .getCollisionShape(level, pos.below())
                        .isEmpty();
    }

    public static boolean is(NpcEntity npc) {
        return npc.getTags().contains(TAG);
    }

    /** Goes away, if they came by themselves. */
    public static void leave(NpcEntity npc) {
        if (npc.isRemoved() || !is(npc)) return;
        if (npc.level() instanceof ServerLevel level)
            level.sendParticles(ParticleTypes.POOF, npc.getX(), npc.getY() + 0.9, npc.getZ(), 14, 0.3, 0.5, 0.3, 0.02);
        npc.discard();
    }

    /** The yaw with which one looks at the other. */
    public static float look(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
    }
}
