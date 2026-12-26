package dev.mce.runtime.timeline;

import dev.mce.data.model.EffectDef;
import dev.mce.data.model.EffectDef.Birth;
import dev.mce.data.model.EffectDef.Layer;
import dev.mce.data.model.EffectDef.Look;
import dev.mce.data.model.EffectDef.Motion;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.function.DoubleFunction;
import org.joml.Vector3f;

/**
 * Where every small picture of an effect is at a moment (D61). Nothing is remembered from the moment before: the
 * same time gives the same picture on every client, so a scene can stop, go back and be looked at in the middle.
 */
public final class EffectMath {
    /** No layer shows more at once, whatever its numbers say. */
    static final int MOST = 600;

    /**
     * @param way where it goes now, for shapes drawn along it
     * @param turn degrees
     * @param color with alpha
     * @param frame which of its pictures it shows now, from 0
     */
    public record Dot(Look look, V3 at, Vector3f way, float size, float turn, int color, int frame) {}

    /**
     * One run of an effect.
     *
     * @param ticks for how long new ones come
     * @param where the place of the effect at a moment of its own time, turned as it is there
     */
    public record Run(EffectDef def, int ticks, int seed, double scale, DoubleFunction<Place> where) {}

    private EffectMath() {}

    public static void dots(Run run, double time, List<Dot> out) {
        if (time < 0) return;
        for (int l = 0; l < run.def.layers().size(); l++) layer(run, l, time, out);
    }

    private static void layer(Run run, int index, double time, List<Dot> out) {
        Layer l = run.def.layers().get(index);
        Birth b = l.birth();
        double from = b.delay(), oldest = time - l.longest();
        int seed = run.seed * 31 + index * 7919;
        if (b.burst()) {
            int every = b.every().orElse(0), last = every == 0 || time < from ? 0 : (int) ((time - from) / every);
            for (int n = last; n >= 0; n--) {
                double t = from + (double) n * every;
                if (t < oldest) break;
                if (t > time || n > 0 && t >= run.ticks) continue;
                for (int i = 0; i < b.count(); i++) dot(run, l, seed + n * 104729 + i * 31, t, time, out);
            }
            return;
        }
        double step = 20.0 / b.count(), end = Math.min(time, Math.max(from, run.ticks));
        long first = Math.max(0, (long) Math.ceil((oldest - from) / step - 1)), to = (long) ((end - from) / step);
        for (long i = Math.max(first, to - MOST); i <= to; i++) {
            double t = from + (i + rand(seed + (int) i * 31, 0) * 0.9) * step;
            if (t <= end) dot(run, l, seed + (int) i * 31, t, time, out);
        }
    }

    private static void dot(Run run, Layer l, int seed, double born, double time, List<Dot> out) {
        Birth b = l.birth();
        Motion m = l.motion();
        double life = b.life() * (0.8 + 0.4 * rand(seed, 1)), age = time - born, part = age / life;
        if (part < 0 || part >= 1) return;
        double s = age / 20, k = run.scale;
        Vector3f p = start(b, seed), wild = unit(seed, 5).mul((float) (m.wild() * (0.4 + 0.6 * rand(seed, 8))));
        float far = p.length();
        Vector3f outward = far > 1e-3f ? new Vector3f(p).div(far) : unit(seed, 9);
        Vector3f speed = new Vector3f((float) m.way().x(), (float) m.way().y(), (float)
                        m.way().z())
                .add(wild);
        double held = Math.exp(-m.slow() * s), way = m.slow() > 0 ? (1 - held) / m.slow() : s;
        // what goes to the middle stops there
        double drawn = m.out() < 0 ? Math.min(way, far / -m.out()) : way;
        p.fma((float) way, speed).fma((float) (m.out() * drawn), outward);
        speed.fma((float) (drawn < way ? 0 : m.out()), outward).mul((float) held);
        if (m.swirl() != 0) {
            float a = (float) (2 * Math.PI * m.swirl() * s);
            p.rotateY(a);
            speed.rotateY(a).add(new Vector3f(p.z, 0, -p.x).mul((float) (2 * Math.PI * m.swirl())));
        }
        if (m.sway() > 0) {
            double a = 2 * Math.PI * (0.45 * s + rand(seed, 12)), c = 2 * Math.PI * (0.37 * s + rand(seed, 13));
            p.add((float) (m.sway() * Math.sin(a)), 0, (float) (m.sway() * Math.sin(c)));
        }
        double drop = m.slow() > 0 ? m.fall() * (s - way) / m.slow() : m.fall() * s * s / 2;
        Place at = run.where.apply(m.follow() ? time : born);
        V3 there = at.point(new V3(p.x * k, p.y * k, p.z * k));
        at.turn().transform(speed);
        speed.y -= (float) (m.fall() * way);
        Look look = l.look();
        double size = Eases.lerp(look.size(), look.sizeEnd().orElse(look.size()), part) * k;
        double turn = look.spin() == 0 ? 0 : 360 * rand(seed, 14) + look.spin() * s * (rand(seed, 15) < 0.5 ? -1 : 1);
        double in = Math.min(1, age / Math.min(3, life * 0.15) + (b.burst() ? 0.5 : 0));
        double alpha = look.alpha() * in * Math.min(1, (1 - part) / 0.4);
        out.add(new Dot(
                look,
                new V3(there.x(), there.y() - drop * k, there.z()),
                speed,
                (float) size,
                (float) turn,
                (int) Math.round(alpha * 255) << 24
                        | mix(look.color(), look.colorEnd().orElse(look.color()), part),
                look.frames() < 2 ? 0 : (int) (age * 0.45 + 16 * rand(seed, 16)) % look.frames()));
    }

    private static Vector3f start(Birth b, int seed) {
        Vector3f p;
        switch (b.from()) {
            case BOX ->
                p = new Vector3f(
                        (float) rand(seed, 2) * 2 - 1, (float) rand(seed, 3) * 2 - 1, (float) rand(seed, 4) * 2 - 1);
            case RING -> {
                double a = 2 * Math.PI * rand(seed, 2);
                p = new Vector3f((float) Math.cos(a), (float) rand(seed, 3) * 2 - 1, (float) Math.sin(a));
            }
            default -> p = unit(seed, 2).mul((float) Math.cbrt(rand(seed, 4)));
        }
        V3 half = b.area();
        return p.mul((float) half.x() / 2, (float) half.y() / 2, (float) half.z() / 2);
    }

    private static Vector3f unit(int seed, int salt) {
        double up = rand(seed, salt) * 2 - 1, a = 2 * Math.PI * rand(seed, salt + 1), r = Math.sqrt(1 - up * up);
        return new Vector3f((float) (r * Math.cos(a)), (float) up, (float) (r * Math.sin(a)));
    }

    /** 0 to 1, always the same for the same numbers. */
    static double rand(int seed, int salt) {
        int h = seed * 0x9E3779B9 + salt * 0x85EBCA6B;
        h = (h ^ h >>> 15) * 0x2C1B3C6D;
        h = (h ^ h >>> 12) * 0x297A2D39;
        h ^= h >>> 15;
        return (h >>> 1) / (double) Integer.MAX_VALUE;
    }

    private static int mix(int a, int b, double part) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            out |= (int) Math.round(Eases.lerp(a >> shift & 255, b >> shift & 255, part)) << shift;
        return out;
    }
}
