package dev.mce.runtime.play;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

/** How much of what somebody says is understood where a player stands (D122); the same for the game and for the eye. */
public final class Overhear {
    /** So much of a line has to be understood to have heard it. */
    static final float LINE = 0.5f;

    private static final double WALL = 1.7, QUIET = 0.5, ALL = 0.45;

    private Overhear() {}

    /** The way of the words, longer through a wall; whoever crouches still listens closer. */
    public static double far(Entity who, Entity ear, boolean quiet) {
        var from = who.getEyePosition();
        var to = ear.getEyePosition();
        double far = from.distanceTo(to);
        var line = new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who);
        if (who.level().clip(line).getType() != HitResult.Type.MISS) far *= WALL;
        if (quiet) far /= QUIET;
        return ear.isCrouching() ? far * 0.85 : far;
    }

    /** 0..1: how many of the words. */
    public static float words(double far, double hear) {
        return (float) Mth.clamp((hear - far) / (hear * (1 - ALL)), 0, 1);
    }
}
