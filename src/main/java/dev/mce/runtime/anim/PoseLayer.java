package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.timeline.Eases;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * A pose track of a scene (D43): poses set right on its time scale. The body is in a pose exactly at
 * its key; a key without a pose ("free") gives it back to what it does by itself.
 */
public final class PoseLayer {
    /** How many ticks before the first key a body starts to move to it. */
    static final int LEAD = 6;

    private final List<TrackKey.Pose> keys = new ArrayList<>();
    private final AnimDef poses;

    public PoseLayer(Track track) {
        for (TrackKey k : track.keys()) keys.add((TrackKey.Pose) k);
        keys.sort(Comparator.comparingInt(TrackKey::t));
        List<AnimDef.Key> held =
                keys.stream().filter(k -> !k.free()).map(TrackKey.Pose::bones).toList();
        poses = new AnimDef(Math.max(1, end()), false, true, 0, held, List.of());
    }

    private int end() {
        return keys.isEmpty() ? 1 : keys.get(keys.size() - 1).t();
    }

    /** How much of the pose shows, 0..1. */
    float weight(double time) {
        TrackKey.Pose before = null;
        for (TrackKey.Pose k : keys) {
            if (k.t() <= time) {
                before = k;
                continue;
            }
            float to = k.free() ? 0 : 1;
            if (before == null) return to * (float) Play.smooth(Math.max(0, 1 - (k.t() - time) / LEAD));
            float from = before.free() ? 0 : 1;
            double part = (time - before.t()) / (k.t() - before.t());
            return from + (to - from) * (float) Eases.apply(before.ease(), Map.of(), part);
        }
        return before == null || before.free() ? 0 : 1;
    }

    public void add(BodyPose out, double time) {
        out.add(poses, time, Math.clamp(weight(time), 0, 1));
    }
}
