package dev.mce.client.scene;

import dev.mce.client.anim.ClientAnims;
import dev.mce.client.effect.ClientEffects;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Scenes that go on by themselves around the player (D76), over and over, by the time of the world. */
final class AlwaysPlaying {
    private static final class One {
        final ScenePlayback scene;
        final SceneThings things;
        double before = -1;
        /** Ticks since it is around the player: its sky comes slowly. */
        int here;

        One(ScenePlayback scene, SceneThings things) {
            this.scene = scene;
            this.things = things;
        }

        double time(float partial) {
            double all = scene.timeline.duration();
            return (Minecraft.getInstance().level.getGameTime() + partial) % all;
        }
    }

    private final Map<Integer, One> all = new HashMap<>();
    private final ClientAnims anims;
    private final StoryLights lights;
    private final SceneSounds sounds = new SceneSounds();

    AlwaysPlaying(ClientAnims anims, StoryLights lights) {
        this.anims = anims;
        this.lights = lights;
    }

    void start(ScenePlayback s) {
        stop(s.instance);
        all.put(s.instance, new One(s, new SceneThings(Map.of(), anims, lights, new Lands(), new Targets())));
    }

    boolean stop(int instance) {
        One gone = all.remove(instance);
        if (gone != null) gone.things.clear();
        if (all.isEmpty()) sounds.release();
        return gone != null;
    }

    void clear() {
        all.values().forEach(o -> o.things.clear());
        all.clear();
        sounds.release();
    }

    /** The sky of the nearest one that has its own; it is there at once only for those who come with it. */
    SceneHeavens.Now sky(float partial) {
        One best = null;
        for (One o : all.values())
            if (o.before >= 0 && !o.scene.timeline.extras().heavens.isEmpty() && (best == null || o.here > best.here))
                best = o;
        return best == null
                ? null
                : new SceneHeavens.Now(best.scene, best.time(partial), Math.min(1, (best.here + partial) / COMES));
    }

    private static final float COMES = 60;

    /** @param worked the scene that is played or edited now: it must not be there twice */
    void tick(String worked) {
        if (Minecraft.getInstance().level == null || Minecraft.getInstance().isPaused()) return;
        for (One o : all.values()) {
            if (o.scene.sceneId.equals(worked)) {
                o.things.clear();
                o.before = -1;
                continue;
            }
            o.things.follow(o.scene);
            o.scene.age++;
            o.here++;
            double now = o.time(0);
            if (o.before >= 0 && now < o.before) o.things.again();
            int from = o.before < 0 || now < o.before ? -1 : (int) o.before;
            boolean joined = o.before < 0 && now > 1; // what has begun before is not caught up with
            if (!joined)
                for (SceneTimeline.Fired f : o.scene.timeline.crossed(from, (int) now))
                    if (f.key() instanceof TrackKey.Audio a) sounds.play(a, o.scene.frame);
            o.before = now;
        }
    }

    void render(RenderLevelStageEvent e, String worked) {
        if (all.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers =
                Minecraft.getInstance().renderBuffers().bufferSource();
        for (One o : all.values())
            if (o.before >= 0 && !o.scene.sceneId.equals(worked))
                o.things.render(o.time(partial), partial, e.getCamera().getPosition(), e.getPoseStack(), buffers);
        buffers.endBatch();
    }

    void effects(ClientEffects.Sink sink, float partial, String worked) {
        for (One o : all.values()) {
            if (o.before < 0 || o.scene.sceneId.equals(worked)) continue;
            double now = o.time(partial);
            o.things.learn(now);
            o.things.effects(sink, now);
        }
    }
}
