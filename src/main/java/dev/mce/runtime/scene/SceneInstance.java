package dev.mce.runtime.scene;

import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.SceneClock;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** One playing scene: clock, viewers and the world changes it has to undo. Server thread only. */
public final class SceneInstance {
    final int id;
    final ResourceLocation sceneId;
    final SceneTimeline timeline;
    final AnchorFrame frame;
    final ServerLevel level;
    final Set<UUID> viewers;
    final long seed;
    final WorldState world;
    final SceneActors actors;
    final SceneClock clock;
    final CarriedLand land = new CarriedLand(this);
    Targets targets;
    /** Somebody waits for its end, to go on in the same tick; gets what its things still bear. */
    java.util.function.Consumer<java.util.Map<String, Integer>> then;
    /** It goes on where it was broken off: what was done before is not done again (D258). */
    boolean goesOn;
    /** A talk in the scene is on, or an author has stopped it. */
    boolean paused, held;
    /** The players are still on their way to it. */
    boolean coming;
    /** They were brought to it from far away. */
    boolean brought;
    /** For going back, see {@link Rewind}; empty when nobody may. */
    final List<Rewind.Moment> past = new ArrayList<>();

    /** What they vote on now, or null. */
    SceneVotes.Open vote;

    int from;
    Rewind.Point before;
    Rewind.Over earlier, over;
    String checkpoint;
    /** Ticks since something has moved it, when it is driven; and the moment that was heard last. */
    int still, heard = -1;

    /** The players keep their bodies and their eyes. */
    boolean live() {
        return timeline.definition().mode() == dev.mce.data.model.Enums.SceneMode.LIVE;
    }

    /** A building on its way (D279): the client has it beside whatever else it plays. */
    boolean apart() {
        return sceneId.getNamespace().equals(Movers.SCENES);
    }

    SceneInstance(
            int id,
            ResourceLocation sceneId,
            SceneTimeline timeline,
            AnchorFrame frame,
            ServerLevel level,
            Set<UUID> viewers,
            long seed,
            WorldState world) {
        this.id = id;
        this.sceneId = sceneId;
        this.timeline = timeline;
        this.frame = frame;
        this.level = level;
        this.viewers = viewers;
        this.seed = seed;
        this.world = world;
        this.clock = new SceneClock(timeline);
        this.actors = new SceneActors(timeline, frame);
    }

    public int id() {
        return id;
    }

    public ResourceLocation sceneId() {
        return sceneId;
    }

    public int tick() {
        return clock.tick();
    }

    public boolean paused() {
        return paused;
    }

    public Set<UUID> viewers() {
        return Set.copyOf(viewers);
    }

    public int viewerCount() {
        return viewers.size();
    }
}
