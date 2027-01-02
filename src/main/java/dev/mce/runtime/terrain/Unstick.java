package dev.mce.runtime.terrain;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/** Whoever stands in new blocks is put on top of them. */
public final class Unstick {
    private Unstick() {}

    public static void from(ServerLevel level, AABB room) {
        if (room == null) return;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, room.inflate(1))) {
            if (e.isSpectator() || e.noPhysics || level.noCollision(e, e.getBoundingBox().deflate(1e-3))) continue;
            for (int i = 1; i < 64; i++)
                if (level.noCollision(e, e.getBoundingBox().move(0, i, 0))) {
                    e.teleportTo(e.getX(), Math.floor(e.getY() + i), e.getZ());
                    e.resetFallDistance();
                    break;
                }
        }
    }
}
