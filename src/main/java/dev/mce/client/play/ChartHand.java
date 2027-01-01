package dev.mce.client.play;

import java.util.function.UnaryOperator;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How a map follows the mouse (D241). The point of the land that was taken hold of stays under the mouse to a hair, over
 * hills and trees too; the eye goes up and down evenly; a map that was let go comes to rest by itself.
 */
public final class ChartHand {
    /** The mouse never holds the land flatter than this, near the horizon a hair would be a mile. */
    private static final double FLAT = 0.2;
    /** How far below the eye the held point has to be, as a part of the distance. */
    private static final double UNDER = 0.12;

    private final ChartStage stage;
    private Vec3 held;
    private double mx, my;
    /** Of the eye over the land, in cells a second. */
    private Vec3 speed = Vec3.ZERO;
    private UnaryOperator<Vec3> limits;
    private int width, height;
    /** What is left of the turn of the wheel. */
    private double nearer;

    public ChartHand(ChartStage stage) {
        this.stage = stage;
    }

    public void take(double x, double y) {
        to(x, y);
        speed = Vec3.ZERO;
        Vec3 way = way(), eye = stage.eye();
        held = on(eye, way, Math.min(stage.under(x, y).y, eye.y - UNDER * stage.away));
    }

    public void to(double x, double y) {
        mx = x;
        my = y;
    }

    public void let() {
        if (limits != null) step(width, height, 0, limits); // where the mouse was last, also when no picture came since
        held = null;
        double most = stage.away * 2.5, much = speed.length();
        if (much > most) speed = speed.scale(most / much);
        if (much < stage.away * 0.05) speed = Vec3.ZERO;
    }

    /** Nothing moves any more by itself. */
    public void rest() {
        held = null;
        speed = Vec3.ZERO;
        nearer = 0;
    }

    public void zoomed(double by) {
        double goal = stage.zoom(stage.away * Math.exp(nearer) * Math.pow(0.88, by));
        nearer = Math.log(goal / stage.away);
    }

    /** At once at the height it should have. */
    public void level() {
        stage.focus = new Vec3(stage.focus.x, height(), stage.focus.z);
    }

    /**
     * Once for each picture.
     *
     * @param within brings the eye back to where it may be
     */
    public void step(int width, int height, float dt, UnaryOperator<Vec3> within) {
        this.width = width;
        this.height = height;
        limits = within;
        double part = nearer * (1 - Math.exp(-dt * 14));
        nearer -= part;
        stage.away *= (float) Math.exp(part);
        Vec3 was = stage.focus;
        double y = was.y + (height() - was.y) * (1 - Math.exp(-dt * 3));
        Vec3 now = new Vec3(was.x, y, was.z);
        if (held != null) {
            stage.aim(width, height);
            Vec3 from = stage.eye().subtract(was); // the eye stands so over what it looks at
            now = new Vec3(was.x, Math.max(y, held.y + UNDER * stage.away - from.y), was.z);
            Vec3 at = on(now.add(from), way(), held.y);
            now = within.apply(now.add(held.x - at.x, 0, held.z - at.z));
            if (dt > 0) speed = speed.lerp(now.subtract(was).multiply(1, 0, 1).scale(1 / dt), 1 - Math.exp(-dt * 22));
        } else {
            now = within.apply(now.add(speed.scale(dt)));
            speed = speed.scale(Math.exp(-dt * 5.5));
        }
        stage.focus = now;
        stage.aim(width, height);
    }

    /** The same places on another piece of land. */
    public void over(ChartLand was, ChartLand now) {
        if (held != null) held = now.from(held, was);
        speed = speed.scale(was.step / (double) now.step);
    }

    double heldHeight() {
        return held.y;
    }

    private Vec3 way() {
        Vec3 w = stage.way(mx, my);
        if (w.y <= -FLAT) return w;
        double flat = Math.max(1e-6, Math.hypot(w.x, w.z)), k = Math.sqrt(1 - FLAT * FLAT) / flat;
        return new Vec3(w.x * k, -FLAT, w.z * k);
    }

    private static Vec3 on(Vec3 eye, Vec3 way, double y) {
        return eye.add(way.scale((eye.y - y) / -way.y));
    }

    /** The land around the middle of the picture, all in all; single hills do not shake the eye. */
    private double height() {
        ChartLand l = stage.land;
        double all = 0, much = 0, far = Math.max(3, stage.away * 0.13);
        for (int i = -4; i <= 4; i++)
            for (int k = -4; k <= 4; k++) {
                double weight = 1 - (i * i + k * k) / 25.0;
                if (weight <= 0) continue;
                int x = Mth.floor(stage.focus.x + i * far / 4), z = Mth.floor(stage.focus.z + k * far / 4);
                if (!l.known(x, z)) continue;
                all += l.at(x, z) * weight;
                much += weight;
            }
        return much < 1 ? stage.focus.y : all / much;
    }
}
