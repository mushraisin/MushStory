package dev.mce.runtime.anim;

import com.google.common.collect.MapMaker;
import dev.mce.data.model.AnimDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Animations one body played lately, oldest first: each new one takes over from the one before (D164). */
public final class PlayList {
    private static final int MEMORY = 4;
    /** To see how fast the body was, ticks. */
    private static final double STEP = 0.5;
    /** How much quicker the body leaves a pose than it got into it. */
    public static final double OUT = 1.3;
    /** Stands for "back to normal": takes over like any animation but moves no bones. */
    public static final AnimDef NOTHING = new AnimDef(1, false, true, 6, List.of(), List.of());

    private static final Map<AnimDef, Boolean> FACES = new MapMaker().weakKeys().makeMap();

    private final List<Play> plays = new ArrayList<>();

    public void start(Play play) {
        Play was = body(plays);
        if (was != null && !moves(play.def())) {
            Play back = back(was, play.start());
            if (back != null) play = back;
        }
        plays.add(play);
        if (plays.size() > MEMORY) plays.remove(plays.get(0) == body(plays) ? 1 : 0);
    }

    /** The last one that is not only a face: a face on its own leaves the body as it is (D253). */
    private static Play body(List<Play> plays) {
        for (int i = plays.size() - 1; i >= 0; i--) if (!faceOnly(plays.get(i).def())) return plays.get(i);
        return null;
    }

    public static boolean faceOnly(AnimDef def) {
        return FACES.computeIfAbsent(def, d -> !d.keys().isEmpty()
                && d.binds().isEmpty()
                && d.keys().stream().allMatch(k -> k.rot().isEmpty() && k.pos().isEmpty()));
    }

    private static boolean moves(AnimDef def) {
        return def.keys().stream()
                .anyMatch(k -> !k.rot().isEmpty() || !k.pos().isEmpty() || !k.face().isEmpty() || !k.facePos().isEmpty() || !k.faceSize().isEmpty());
    }

    /** It has keys, but none of them moves anything: the hands in the own eyes of the player are then those of the game. */
    public static boolean still(AnimDef def) {
        return !moves(def) && def.binds().isEmpty() && def.events().isEmpty() && !def.hold();
    }

    /** Out of a pose the body goes the way it came, only quicker (D149); null when it was not in one. */
    private static Play back(Play was, double now) {
        AnimDef out = was.loop() && was.total(now) >= was.def().into() ? was.def().out() : null;
        return out == null ? null : new Play(out, now, false, OUT);
    }

    /** The same for plays that are known beforehand. */
    public static List<Play> linked(List<Play> plays) {
        List<Play> all = new ArrayList<>(plays);
        for (int i = 1; i < all.size(); i++) {
            Play back = moves(all.get(i).def())
                    ? null
                    : back(all.get(i - 1), all.get(i).start());
            if (back != null) all.set(i, back);
        }
        return all;
    }

    public Play last() {
        return plays.isEmpty() ? null : plays.get(plays.size() - 1);
    }

    /** Nothing of it is seen any more. */
    public boolean over(double now) {
        Play p = last();
        return p == null || (p.def().keys().isEmpty() ? p.start() : ends(p)) + Drift.LONGEST < now;
    }

    public void pose(BodyPose out, double now) {
        stack(out, plays, now);
    }

    /** Something the body does from a moment on; {@code play} is null when it is let go. */
    private record Part(Play play, double from, int blend) {
        void raw(BodyPose p, double now) {
            if (play != null) p.add(play.def(), play.time(now), 1);
        }
    }

    /** When a movement that is over by itself lets the body go. */
    private static double ends(Play p) {
        if (p.loop() || p.def().hold()) return Double.POSITIVE_INFINITY;
        double left = p.def().length() - p.from();
        return p.start() + (left - Math.min(p.def().blend(), left / 3)) / p.speed();
    }

    /** What the plays make of a body that stands or goes as {@code out} says. */
    public static void stack(BodyPose out, List<Play> all, double now) {
        List<Play> plays = all.stream().filter(p -> !faceOnly(p.def())).toList();
        bodies(out, plays, now);
        if (plays.size() == all.size()) return;
        for (int i = 0; i < all.size(); i++) {
            Play p = all.get(i);
            if (p.start() > now || !faceOnly(p.def())) continue;
            double end = Math.min(ends(p), i + 1 < all.size() ? all.get(i + 1).start() : Double.POSITIVE_INFINITY);
            double soft = Math.max(1, p.def().blend());
            double much = Math.min(1, (now - p.start() + 1) / soft) * Math.clamp(1 - (now - end) / soft, 0, 1);
            if (much > 0) out.add(p.def(), p.time(now), (float) much);
        }
    }

    private static void bodies(BodyPose out, List<Play> plays, double now) {
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < plays.size(); i++) {
            Play p = plays.get(i);
            if (p.start() > now) break;
            double next = i + 1 < plays.size() ? plays.get(i + 1).start() : Double.POSITIVE_INFINITY;
            if (next <= p.start()) continue;
            boolean still = p.def().keys().isEmpty();
            parts.add(new Part(still ? null : p, p.start(), p.def().blend()));
            double end = ends(p);
            if (!still && end < next && end <= now) parts.add(new Part(null, end, p.def().blend()));
        }
        if (parts.isEmpty()) return;
        int last = parts.size() - 1;
        Part p = parts.get(last);
        if (now - p.from >= reach(p)) p.raw(out, now);
        else out.set(shown(parts, last, now, out));
    }

    private static double reach(Part p) {
        return p.blend <= 0 ? 0 : Math.max(Drift.LONGEST, p.blend * 1.5);
    }

    private static BodyPose shown(List<Part> parts, int i, double now, BodyPose base) {
        BodyPose out = base.copy();
        if (i < 0) return out;
        Part p = parts.get(i);
        p.raw(out, now);
        if (now - p.from >= reach(p)) return out;
        BodyPose is = base.copy(), then = base.copy();
        p.raw(is, p.from);
        p.raw(then, p.from - STEP);
        Drift.of(shown(parts, i - 1, p.from, base), shown(parts, i - 1, p.from - STEP, base), is, then, STEP, p.blend)
                .onto(out, now - p.from);
        return out;
    }
}
