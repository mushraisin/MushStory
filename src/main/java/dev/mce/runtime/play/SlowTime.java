package dev.mce.runtime.play;

import net.minecraft.server.level.ServerPlayer;

/** The world goes slower for a moment, only while nobody else is in it (D87). */
final class SlowTime {
    private static final float USUAL = 20;

    private final float low;
    private ServerPlayer slowed;
    private float rate = USUAL;

    SlowTime(float low) {
        this.low = low;
    }

    void tick(ServerPlayer p, boolean on) {
        boolean alone = p.server.getPlayerCount() == 1;
        if (slowed == null) {
            if (!on || !alone) return;
            slowed = p;
        }
        if (slowed != p || !alone) {
            usual();
            return;
        }
        rate = Math.clamp(rate + (on ? -4 : 3), low, USUAL); // time gives way within a third of a second
        if (rate == USUAL) usual();
        else p.server.tickRateManager().setTickRate(rate);
    }

    void usual() {
        if (slowed != null) slowed.server.tickRateManager().setTickRate(USUAL);
        slowed = null;
        rate = USUAL;
    }
}
