package dev.mce.runtime.npc;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.LookControl;

/**
 * Where a character looks. While it stands, wherever it is told to. While it walks, only as far as a neck goes:
 * at somebody behind it looks over the shoulder now and then, and at the way in between.
 */
final class NpcGaze extends LookControl {
    /** Degrees from the way: up to the first it looks at somebody all the time, from the second on it glances. */
    private static final float EASY = 56, FAR = 64;
    /** So far the head goes when it glances back. */
    private static final float SHOULDER = 60;
    /** Ticks. */
    private static final int GLANCES = 20, AHEAD = 70;

    private boolean back;
    private int left, side;

    NpcGaze(NpcFrame npc) {
        super(npc);
    }

    @Override
    public void tick() {
        float to = lookAtCooldown > 0 && walks() ? getYRotD().orElse(mob.getYRot()) : mob.getYRot();
        float off = Mth.wrapDegrees(to - mob.getYRot());
        back = Math.abs(off) > (back ? EASY : FAR);
        if (!back) {
            left = 0;
            super.tick();
            return;
        }
        // straight behind there are two shoulders: it stays with the one it has begun with
        if (left == 0) left = GLANCES + mob.getRandom().nextInt(12);
        if (left == 1) left = -AHEAD - mob.getRandom().nextInt(70);
        else left += left > 0 ? -1 : 1;
        if (left > 0 && (side == 0 || Math.abs(off) < 140)) side = off < 0 ? -1 : 1;
        if (left < 0) side = 0;
        lookAtCooldown--;
        mob.yHeadRot = rotateTowards(mob.yHeadRot, mob.getYRot() + side * SHOULDER, 8);
        mob.setXRot(rotateTowards(mob.getXRot(), 0, 6));
        clampHeadRotationToBody();
    }

    private boolean walks() {
        double x = mob.getX() - mob.xo, z = mob.getZ() - mob.zo;
        return !mob.getNavigation().isDone() || x * x + z * z > 1e-4;
    }
}
