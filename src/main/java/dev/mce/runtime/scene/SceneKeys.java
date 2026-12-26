package dev.mce.runtime.scene;

import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.PlayerContext;
import dev.mce.runtime.timeline.SceneTimeline;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** What the keys of a scene do on the server. */
final class SceneKeys {
    private final SceneDirector director;
    private final VariableStore variables;

    SceneKeys(SceneDirector director, VariableStore variables) {
        this.director = director;
        this.variables = variables;
    }

    /** One of several has skipped it: what counts in the story still comes to them (D215). */
    void skipped(SceneInstance s, ServerPlayer p) {
        int now = s.clock.tick();
        s.timeline.definition().tracks().stream()
                .flatMap(t -> t.keys().stream())
                .filter(k -> k.t() > now)
                .sorted(java.util.Comparator.comparingInt(TrackKey::t))
                .forEach(k -> {
                    if (k instanceof TrackKey.Do d)
                        Actions.run(p, SceneActions.here(d.actions(), s), "scene " + s.sceneId);
                    else if (k instanceof TrackKey.SetVar v)
                        variables.apply(v.var(), p.getUUID(), v.op(), Evaluator.eval(v.value(), director.context(p.getUUID())));
                });
    }

    void fire(SceneInstance s, SceneTimeline.Fired f, SceneDirector.DialoguePort dialogues) {
        List<ServerPlayer> online = director.online(s).toList();
        switch (f.key()) {
            case TrackKey.SetVar v -> {
                for (ServerPlayer p : Audience.players(online.stream())) {
                    PlayerContext ctx = director.context(p.getUUID());
                    variables.apply(v.var(), p.getUUID(), v.op(), Evaluator.eval(v.value(), ctx));
                }
            }
            case TrackKey.Dialogue d -> {
                boolean any = false;
                for (ServerPlayer p : Audience.acting(online.stream())) any |= dialogues.startDialogue(p, d.dialogue());
                if (d.await() && any) {
                    s.paused = true;
                    director.sync(s, false, ScenePayloads.Clock.GOING);
                }
            }
            case TrackKey.Do d ->
                Audience.players(online.stream())
                        .forEach(p -> Actions.run(p, SceneActions.here(d.actions(), s), "scene " + s.sceneId));
            case TrackKey.Checkpoint c -> s.checkpoint = c.name();
            case TrackKey.Anim a -> s.actors.animate(f.target(), a);
            case TrackKey.Particle p -> s.world.particle(p);
            case TrackKey.World w -> s.world.apply(w);
            default -> {
                // camera-side keys (audio, anim, shake, fade, flash) are drawn by clients
            }
        }
    }
}
