package dev.mce.runtime.stage;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Particles that are seen from afar, too: the game itself shows none that are farther than two chunks. */
public final class Puffs {
    private static final double NEAR = 30, FAR = 220;

    private Puffs() {}

    public static void send(ServerLevel level, ParticleOptions what, Vec3 at, int count, double wide, double high, double speed) {
        for (ServerPlayer p : level.players()) {
            double far = p.position().distanceTo(at);
            if (far < FAR) level.sendParticles(p, what, far > NEAR, at.x, at.y, at.z, count, wide, high, wide, speed);
        }
    }
}
