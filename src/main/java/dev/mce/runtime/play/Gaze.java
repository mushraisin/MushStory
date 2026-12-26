package dev.mce.runtime.play;

import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Whether somebody looks at something (D112). A little wider than the screen, so that nothing is caught moving. */
final class Gaze {
    private static final double FAR = 64, WIDE = 66, HIGH = 50;

    private Gaze() {}

    /** @param open whose eyes are open now */
    static boolean on(ServerLevel level, AABB what, Predicate<ServerPlayer> open) {
        for (ServerPlayer p : level.players())
            if (!p.isSpectator() && !p.isSleeping() && open.test(p) && sees(p, what)) return true;
        return false;
    }

    static boolean sees(ServerPlayer p, AABB what) {
        Vec3 eye = p.getEyePosition(), middle = what.getCenter();
        if (what.distanceToSqr(eye) > FAR * FAR) return false;
        if (what.inflate(0.3).contains(eye)) return true;
        for (int i = 0; i < 9; i++) {
            Vec3 at = i == 8
                    ? middle
                    : new Vec3(
                                    (i & 1) == 0 ? what.minX : what.maxX,
                                    (i & 2) == 0 ? what.minY : what.maxY,
                                    (i & 4) == 0 ? what.minZ : what.maxZ)
                            .lerp(middle, 0.1);
            if (before(p, eye, at) && clear(p, eye, at, what)) return true;
        }
        return false;
    }

    private static boolean before(ServerPlayer p, Vec3 eye, Vec3 at) {
        Vec3 way = at.subtract(eye);
        double turn = Math.toDegrees(Math.atan2(-way.x, way.z)) - p.getYRot();
        double lift = -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())) - p.getXRot();
        // looking steeply down or up the sides are seen much wider
        double wide = WIDE / Math.max(0.35, Math.cos(Math.toRadians(p.getXRot())));
        return Math.abs(Mth.wrapDegrees(turn)) < wide && Math.abs(lift) < HIGH;
    }

    private static boolean clear(ServerPlayer p, Vec3 eye, Vec3 at, AABB what) {
        var line = new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p);
        // the thing itself does not hide it
        return what.inflate(0.05).contains(p.level().clip(line).getLocation());
    }

    /** Light falls on it: of the world, or of what a player holds. */
    static boolean lit(ServerLevel level, AABB what) {
        Vec3 at = what.getCenter();
        if (level.getMaxLocalRawBrightness(net.minecraft.core.BlockPos.containing(at)) > 1) return true;
        for (ServerPlayer p : level.players()) if (Handlights.falls(p, at) || Lenses.shows(p, at)) return true;
        return false;
    }
}
