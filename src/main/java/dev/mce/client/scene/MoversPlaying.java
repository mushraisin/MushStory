package dev.mce.client.scene;

import dev.mce.client.anim.ClientAnims;
import dev.mce.client.light.StoryLights;
import dev.mce.runtime.net.ScenePayloads;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Buildings on their way around the player (D279): any number at once, beside whatever scene goes on. */
final class MoversPlaying {
    /** Ticks one is still drawn after it has come: its blocks are in the world a little later than the news. */
    private static final int STAYS = 6, HOLDS = 2;

    private record One(ScenePlayback scene, SceneThings things) {}

    private final Map<Integer, One> all = new HashMap<>();
    private final ClientAnims anims;
    private final StoryLights lights;
    private final Lands lands;

    MoversPlaying(ClientAnims anims, StoryLights lights, Lands lands) {
        this.anims = anims;
        this.lights = lights;
        this.lands = lands;
    }

    static boolean is(String sceneId) {
        return sceneId.startsWith(dev.mce.runtime.scene.Movers.SCENES + ":");
    }

    void start(ScenePlayback s) {
        all.entrySet().removeIf(e -> {
            boolean same = e.getValue().scene.sceneId.equals(s.sceneId);
            if (same && e.getKey() != s.instance) lands.over(e.getKey());
            if (same) e.getValue().things.clear();
            return same;
        });
        s.live = true;
        all.put(s.instance, new One(s, new SceneThings(Map.of(), anims, lights, lands, new Targets())));
    }

    void sync(ScenePayloads.Clock p) {
        One o = all.get(p.instance());
        if (o != null) o.scene.sync(p);
    }

    /** @return whether it is one of them */
    boolean stop(int instance) {
        One o = all.get(instance);
        if (o == null) return false;
        if (o.scene.closing < 0) o.scene.closing = 0;
        return true;
    }

    void clear() {
        all.values().forEach(o -> o.things.clear());
        all.clear();
    }

    void tick() {
        if (all.isEmpty() || Minecraft.getInstance().isPaused()) return;
        all.entrySet().removeIf(e -> {
            One o = e.getValue();
            if (o.scene.closing >= 0 && ++o.scene.closing > STAYS) {
                o.things.clear();
                lands.over(e.getKey());
                return true;
            }
            o.things.follow(o.scene);
            o.scene.age++;
            if (o.scene.closing < 0) o.scene.advance();
            return false;
        });
    }

    List<Deck> with(List<Deck> others) {
        List<Deck> out = new ArrayList<>(others);
        for (One o : all.values()) if (o.scene.closing <= HOLDS) out.addAll(o.things.decks());
        return out;
    }

    String describe() {
        StringBuilder out = new StringBuilder();
        all.forEach((id, o) -> out.append(" mover #").append(id).append(" tick ").append(o.scene.tick));
        return out.toString();
    }

    void render(RenderLevelStageEvent e) {
        if (all.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        for (One o : all.values()) {
            o.things.follow(o.scene);
            o.things.render(o.scene.time(partial), partial, e.getCamera().getPosition(), e.getPoseStack(), buffers);
        }
        buffers.endBatch();
    }
}
