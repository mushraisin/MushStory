package dev.mce.client.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Enums.Mood;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.anim.PlayList;
import dev.mce.runtime.anim.Speech;
import java.util.HashMap;
import java.util.Map;

/** What characters do about something for a moment, over whatever their bodies do anyway (D119). */
public final class Reactions {
    private static final double GOES = 8;

    private static final class One {
        final PlayList plays = new PlayList();
        Mood mood = Mood.NEUTRAL;
        double start;
        /** When the face goes back to normal. */
        double end = Double.POSITIVE_INFINITY;
        /** The movement has been told to stop. */
        boolean stopped;
    }

    private final Map<Integer, One> all = new HashMap<>();

    /** @param once nobody says when it is over: the face goes with the movement */
    void begin(int entity, AnimDef def, boolean lasts, boolean once, Mood mood, long now) {
        One o = all.computeIfAbsent(entity, k -> new One());
        o.plays.start(new Play(def, now, lasts && !def.hold() || def.loop(), 1));
        o.mood = mood;
        o.start = now;
        o.stopped = false;
        o.end = once && !def.loop() && !def.hold() ? now + Math.max(5, def.length() - GOES) : Double.POSITIVE_INFINITY;
    }

    void end(int entity, long now) {
        One o = all.get(entity);
        if (o == null || o.stopped) return;
        o.end = Math.min(o.end, now);
        o.stopped = true;
        o.plays.start(new Play(PlayList.NOTHING, now));
    }

    /** What is on their face, also while they speak. */
    Mood mood(int entity, long now) {
        One o = all.get(entity);
        return o == null || o.end <= now ? Mood.NEUTRAL : o.mood;
    }

    void tick(long now) {
        all.values().removeIf(o -> o.end + GOES < now && o.plays.over(now));
    }

    boolean busy(int entity) {
        return all.containsKey(entity);
    }

    void clear() {
        all.clear();
    }

    void apply(BodyPose out, int entity, double time) {
        One o = all.get(entity);
        if (o == null) return;
        o.plays.pose(out, time);
        double left = Math.clamp(1 - (time - o.end) / GOES, 0, 1);
        if (left > 0) Speech.apply(out, "", o.mood, time - o.start, Speech.PACE, (float) left);
    }
}
