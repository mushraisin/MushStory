package dev.mce.client.scene;

import dev.mce.data.model.AnimDef;
import dev.mce.client.anim.OwnMove;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.ArrayList;
import java.util.List;

/** What a 3D model does at a moment of a scene (D59), so the time scale shows it as it will be. */
final class SceneMoves {
    private static final double BLEND = 5;

    private SceneMoves() {}

    static List<OwnMove> of(ScenePlayback scene, String id, double partial) {
        double time = scene.time((float) partial);
        return of(scene.timeline, id, time, scene.instance < 0 ? time : scene.age + partial);
    }

    static List<OwnMove> of(SceneTimeline scene, String id, double time, double alive) {
        List<OwnMove> out = new ArrayList<>();
        out.add(new OwnMove("idle", alive, true, false, 1));
        scene.walk(id, time).ifPresent(w -> {
            float how = (float) Math.min(1, Math.abs(w.speed()) / 0.05);
            if (how > 0.05f) out.add(new OwnMove("walk", w.distance() / AnimDef.STRIDE, true, true, how));
        });
        for (List<TrackKey.Anim> layer : scene.animations(id, time)) {
            for (int i = Math.max(0, layer.size() - 2); i < layer.size(); i++) {
                TrackKey.Anim k = layer.get(i);
                if (none(k)) continue;
                double in = in(k, time);
                if (i + 1 < layer.size() && none(layer.get(i + 1))) in *= 1 - in(layer.get(i + 1), time);
                double speed = k.speed() > 0 ? k.speed() : 1;
                if (in > 0)
                    out.add(new OwnMove(
                            k.anim().getPath(), (time - k.t()) * speed + k.from(), k.loop(), false, (float) in));
            }
        }
        return out;
    }

    private static boolean none(TrackKey.Anim k) {
        return k.anim().toString().equals("mce:none");
    }

    private static double in(TrackKey.Anim k, double time) {
        return Play.smooth(
                Math.clamp((time - k.t()) / k.blend().map(Integer::doubleValue).orElse(BLEND), 0, 1));
    }
}
