package dev.mce.runtime.npc;

import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Several characters who stand together or walk side by side (D122). */
public final class Company {
    /** Between two who talk, between two who walk, and as far as the first one goes ahead. */
    private static final double NEAR = 1.7, SIDE = 1.15, AHEAD = 3.2;

    private static final int STUCK = 160;

    private final List<NpcEntity> all;
    private final double speed;
    private List<Vec3> way = List.of();
    private int next, late;

    public Company(List<NpcEntity> all, double speed) {
        this.all = all;
        this.speed = speed;
    }

    /** From here they walk; {@code next}: where on the way they are already. */
    public void way(List<Vec3> way, int next) {
        this.way = way;
        this.next = next;
    }

    public int next() {
        return next;
    }

    /** Nobody may see how they are put somewhere. */
    private static boolean unseen(NpcEntity n) {
        return n.level().getNearestPlayer(n, 24) == null;
    }

    private NpcEntity first() {
        return all.get(0);
    }

    /** They come to the first one. Returns whether all are there. */
    public boolean come() {
        boolean there = true;
        for (int i = 1; i < all.size(); i++) {
            NpcEntity n = all.get(i);
            double far = flat(n.position(), first().position());
            if (far < NEAR + 1.1 && n.getNavigation().isDone() || far < NEAR) {
                n.getNavigation().stop();
                continue;
            }
            there = false;
            Vec3 at = first().position().add(aside(n, i).scale(NEAR));
            if (late > STUCK && unseen(n)) n.teleportTo(at.x, at.y, at.z);
            else n.motion().walkTo(at, speed);
        }
        late = there ? 0 : late + 1;
        return there;
    }

    /** From the first one to where another stands: from where they come, but not two at one place. */
    private Vec3 aside(NpcEntity n, int i) {
        Vec3 v = n.position().subtract(first().position()).multiply(1, 0, 1);
        double a = v.length() < 0.1 ? 0 : Math.atan2(v.z, v.x);
        for (int k = 1; k < i; k++) {
            Vec3 o = all.get(k).position().subtract(first().position());
            double by = Mth.wrapDegrees(Math.toDegrees(a - Math.atan2(o.z, o.x)));
            if (Math.abs(by) < 50) a += Math.toRadians((by < 0 ? -50 : 50) - by);
        }
        return new Vec3(Math.cos(a), 0, Math.sin(a));
    }

    /** They walk along the way, side by side. Returns whether they are at its end. */
    public boolean walk() {
        if (next >= way.size()) return come();
        NpcEntity lead = first();
        Vec3 to = way.get(next);
        if (flat(lead.position(), to) < 0.8) {
            next++;
            late = 0;
            return false;
        }
        boolean waits = false;
        Vec3 ahead = to.subtract(lead.position()).multiply(1, 0, 1).normalize();
        for (int i = 1; i < all.size(); i++) {
            NpcEntity n = all.get(i);
            double side = (i % 2 == 1 ? 1 : -1) * SIDE * ((i + 1) / 2);
            Vec3 at = lead.position().add(-ahead.z * side, 0, ahead.x * side).add(ahead.scale(1.2));
            double far = flat(n.position(), at);
            waits |= far > AHEAD;
            // who is behind walks a little faster until they are side by side
            n.getNavigation().moveTo(at.x, at.y, at.z, speed * Mth.clamp(0.75 + far * 0.22, 0.8, 1.6));
        }
        if (waits) lead.getNavigation().stop();
        else lead.motion().walkTo(to, speed);
        if (++late > STUCK * 3 && all.stream().allMatch(Company::unseen)) {
            for (NpcEntity n : all) n.teleportTo(to.x, to.y, to.z);
            late = 0;
        }
        return false;
    }

    /** Near enough to talk on the way. */
    public boolean together() {
        return all.stream().allMatch(n -> flat(n.position(), first().position()) < NEAR * 2);
    }

    public void stop() {
        for (NpcEntity n : all) n.getNavigation().stop();
    }

    /** Looks at something, and turns to it when standing. */
    public static void look(NpcEntity n, Vec3 at) {
        n.getLookControl().setLookAt(at.x, at.y, at.z, 20, 30);
        if (!n.getNavigation().isDone()) return;
        float yaw = (float) Math.toDegrees(Math.atan2(n.getX() - at.x, at.z - n.getZ()));
        if (Math.abs(Mth.wrapDegrees(yaw - n.yBodyRot)) < 12) return;
        n.setYRot(Mth.approachDegrees(n.getYRot(), yaw, 14));
        n.yBodyRot = Mth.approachDegrees(n.yBodyRot, yaw, 14);
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }
}
