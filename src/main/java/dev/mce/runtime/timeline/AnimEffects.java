package dev.mce.runtime.timeline;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The effects that the animations of a scene let out (D62), found before it plays: so they are there also
 * when the time mark jumps, like the effects of the scene itself.
 */
public final class AnimEffects {
    /** An animation that goes round and round shall not fill the scene. */
    private static final int MOST = 200;

    private AnimEffects() {}

    public static List<TrackKey.Effect> of(SceneDef scene, Function<TrackKey.Anim, AnimDef> defs) {
        List<TrackKey.Effect> out = new ArrayList<>();
        for (Track track : scene.tracks()) {
            if (track.type() != Track.Type.ANIM
                    || track.muted()
                    || track.target().isEmpty()) continue;
            for (int i = 0; i < track.keys().size(); i++) {
                TrackKey.Anim key = (TrackKey.Anim) track.keys().get(i);
                // the next one on this track takes over
                int end = i + 1 < track.keys().size() ? track.keys().get(i + 1).t() : scene.duration();
                add(out, key, defs.apply(key), end, track.target().get());
            }
        }
        return out;
    }

    private static void add(List<TrackKey.Effect> out, TrackKey.Anim key, AnimDef def, int end, String who) {
        boolean loop = key.loop() || def.loop();
        double speed = key.speed() > 0 ? key.speed() : 1;
        for (AnimDef.Event e : def.events()) {
            if (e.effect().isEmpty()) continue;
            for (int round = 0; out.size() < MOST; round++) {
                double t = key.t() + (e.t() + (double) round * def.round() - key.from()) / speed;
                if (t >= end) break;
                if (t >= key.t())
                    out.add(new TrackKey.Effect(
                            (int) Math.round(t),
                            e.effect().get(),
                            Optional.empty(),
                            Optional.of(who),
                            e.at(),
                            V3.ZERO,
                            1,
                            0));
                if (!loop || e.t() < def.into()) break;
            }
        }
    }
}
