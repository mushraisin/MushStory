package dev.mce.editor;

import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How a camera gets around somebody without going through walls (D184): to the left or to the right, and nearer when
 * there is little room.
 *
 * @param from the view it begins with
 * @param turn how far around, in degrees
 */
record RoundWay(ShotKeys.View from, double turn) {
    static RoundWay best(AnchorFrame frame, ShotKeys.View v, V3 middle, double turn) {
        RoundWay best = null;
        int least = Integer.MAX_VALUE;
        for (double part : new double[] {1, 0.75, 0.55})
            for (double t : new double[] {turn, -turn}) {
                RoundWay way = new RoundWay(nearer(v, middle, part), t);
                int walls = way.walls(frame, middle);
                if (walls >= least) continue;
                least = walls;
                best = way;
            }
        return best;
    }

    private static ShotKeys.View nearer(ShotKeys.View v, V3 m, double part) {
        V3 p = v.pos();
        V3 at = new V3(m.x() + (p.x() - m.x()) * part, m.y() + (p.y() - m.y()) * part, m.z() + (p.z() - m.z()) * part);
        return new ShotKeys.View(at, v.pitch(), v.yaw(), v.roll(), v.fov());
    }

    /** From how many places on the way the middle cannot be seen. */
    private int walls(AnchorFrame frame, V3 m) {
        double x = from.pos().x() - m.x(), z = from.pos().z() - m.z();
        double far = Math.hypot(x, z) + 0.3, angle = Math.atan2(z, x);
        int out = 0;
        for (int i = 0; i <= 12; i++) {
            double a = angle + Math.toRadians(turn) * i / 12;
            if (blocked(frame, m, new V3(m.x() + Math.cos(a) * far, from.pos().y(), m.z() + Math.sin(a) * far))) out++;
        }
        return out;
    }

    static boolean blocked(AnchorFrame frame, V3 a, V3 b) {
        Minecraft mc = Minecraft.getInstance();
        V3 p = frame.toWorld(a), q = frame.toWorld(b);
        return mc.level.clip(new ClipContext(
                                new Vec3(p.x(), p.y(), p.z()),
                                new Vec3(q.x(), q.y(), q.z()),
                                ClipContext.Block.VISUAL,
                                ClipContext.Fluid.NONE,
                                mc.player))
                        .getType()
                != HitResult.Type.MISS;
    }
}
