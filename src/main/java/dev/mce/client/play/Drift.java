package dev.mce.client.play;

import dev.mce.data.model.Power;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** How the player floats where nothing weighs (D282): pushes are weak, nothing stops by itself, a wall throws one back. */
final class Drift {
    /** Blocks a tick for each tick, and the most one gets to. */
    private static final double PUSH = 0.011, MOST = 0.42;
    /** So much of the speed is kept each tick. */
    private static final double KEEPS = 0.986;
    /** One sinks no faster than so after it. */
    private static final double SINKS = 0.3;

    private Vec3 speed = Vec3.ZERO, was = Vec3.ZERO;
    private boolean floats;
    private boolean sinks;
    private int age;
    private float roll, rollWas;
    private double ahead, side, up;

    boolean floats() {
        return floats;
    }

    void reset() {
        floats = sinks = false;
        roll = rollWas = 0;
    }

    /** What the keys say goes here and not into walking. */
    void input(MovementInputUpdateEvent e) {
        if (!floats) return;
        var in = e.getInput();
        ahead = in.forwardImpulse;
        side = in.leftImpulse;
        up = (in.jumping ? 1 : 0) - (in.shiftKeyDown ? 1 : 0);
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    /** @param in the power that bears the player now, or null */
    void tick(LocalPlayer p, SeenPower in) {
        rollWas = roll;
        age++;
        boolean can = !p.getAbilities().flying && !p.isPassenger() && !p.isSpectator() && !p.isDeadOrDying() && !p.isSleeping();
        if (in == null || !can) {
            if (floats) sinks = true;
            floats = false;
            roll *= 0.85f;
            if (!can || p.onGround() || p.isInWater()) sinks = false;
            Vec3 v = p.getDeltaMovement();
            if (sinks && v.y < -SINKS) p.setDeltaMovement(v.x, -SINKS, v.z);
            return;
        }
        if (!floats) {
            speed = p.getDeltaMovement().multiply(1, 0.4, 1).add(0, p.onGround() ? 0.09 : 0, 0);
            was = p.position();
            ahead = side = up = 0;
        } else speed = bounced(speed, p.position().subtract(was));
        floats = true;
        speed = in.what instanceof Power.Weightless w ? air(p, in, w) : ray(p, in);
        double fast = speed.length();
        if (fast > MOST) speed = speed.scale(MOST / fast);
        was = p.position();
        p.setSprinting(false);
        p.setDeltaMovement(speed);
        p.resetFallDistance();
        double turn = Math.toRadians(p.getYRot()), across = speed.x * Math.cos(turn) + speed.z * Math.sin(turn);
        roll += ((float) (across * 26 + 2.6 * Math.sin(age * 0.045)) - roll) * 0.06f;
    }

    private Vec3 air(LocalPlayer p, SeenPower in, Power.Weightless w) {
        Vec3 look = p.getLookAngle(), left = new Vec3(0, 1, 0).cross(look).normalize();
        Vec3 v = speed.add(look.scale(ahead * PUSH)).add(left.scale(side * PUSH * 0.8)).add(0, up * PUSH, 0);
        if (up == 0) {
            double top = w.self() ? p.getY() + 1 : in.at.y + w.high() * 0.8;
            double want = w.rise() / 20 * Math.clamp((top - p.getY()) / 3, -1, 1) + 0.012 * Math.sin(age * 0.06);
            v = v.add(0, (want - v.y) * 0.02, 0);
        }
        if (p.onGround() && v.y < 0.03) v = new Vec3(v.x, 0.03, v.z); // the ground holds nobody
        return v.scale(KEEPS);
    }

    /** It bears along itself and keeps one in its middle. */
    private Vec3 ray(LocalPlayer p, SeenPower in) {
        Vec3 way = in.from.subtract(in.foot(1)), on = way.normalize(), me = p.position().add(0, 0.9, 0).subtract(in.foot(1));
        double far = me.dot(on);
        if (far > way.length() - 2) on = on.scale(0.05); // at its end one hangs
        Vec3 middle = in.foot(1).add(way.normalize().scale(far)).subtract(p.position().add(0, 0.9, 0));
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot()), left = new Vec3(0, 1, 0).cross(look);
        boolean goes = ahead != 0 || side != 0; // whoever wants to gets out of it
        Vec3 want = on.scale(0.17).add(middle.scale(goes ? 0 : 0.05)).add(look.scale(ahead * 0.16)).add(left.scale(side * 0.16));
        return speed.add(want.subtract(speed).scale(0.1));
    }

    /** Where it could not go on it is thrown back a little. */
    private static Vec3 bounced(Vec3 v, Vec3 went) {
        return new Vec3(one(v.x, went.x), one(v.y, went.y), one(v.z, went.z));
    }

    private static double one(double v, double went) {
        return Math.abs(v) > 0.03 && Math.abs(went) < Math.abs(v) * 0.3 ? -v * 0.4 : v;
    }

    void angles(ViewportEvent.ComputeCameraAngles e) {
        float r = Mth.lerp((float) e.getPartialTick(), rollWas, roll);
        if (Math.abs(r) > 0.01f) e.setRoll(e.getRoll() + r);
    }
}
