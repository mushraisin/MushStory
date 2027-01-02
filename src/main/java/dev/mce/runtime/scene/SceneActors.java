package dev.mce.runtime.scene;

import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleFunction;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The NPC actors of one playing scene (M5): spawned at start, moved by their actor track on the
 * server every tick (clients see them through normal entity sync), removed or released at the end.
 */
final class SceneActors {
    private final Map<String, NpcEntity> actors = new LinkedHashMap<>();
    private final SceneTimeline timeline;
    private final AnchorFrame frame;

    SceneActors(SceneTimeline timeline, AnchorFrame frame) {
        this.timeline = timeline;
        this.frame = frame;
    }

    void spawn(NpcService npcs, ServerLevel level) {
        for (SceneDef.ActorBinding b : timeline.definition().actors()) {
            if (npcs.def(b.npc()).isEmpty()) continue;
            V3 local = timeline.actor(b.id(), 0).map(Pose::pos).or(b::spawn).orElse(new V3(0, 0, 0));
            V3 w = frame.toWorld(local);
            float yaw = timeline.actor(b.id(), 0)
                    .map(p -> frame.toWorldYaw(p.yaw()))
                    .orElse(frame.yaw() + 180);
            NpcEntity npc = npcs.spawn(level, b.npc(), new Vec3(w.x(), w.y(), w.z()), yaw);
            npc.markSceneActor();
            actors.put(b.id(), npc);
        }
    }

    /** Moves actors to their track pose at {@code tick}; turns heads toward look-at targets. */
    void tick(int tick, DoubleFunction<Optional<V3>> playerEye) {
        actors.forEach((id, npc) -> {
            if (npc.isRemoved()) return;
            Optional<Pose> pose = timeline.actor(id, tick);
            if (pose.isEmpty()) return;
            V3 w = frame.toWorld(pose.get().pos());
            float yaw = frame.toWorldYaw(pose.get().yaw());
            npc.moveTo(w.x(), w.y(), w.z(), yaw, pose.get().pitch());
            npc.setYBodyRot(yaw);
            float[] head = timeline.head(id, pose.get(), tick, timeline.resolver(playerEye));
            npc.setYHeadRot(frame.toWorldYaw(head[1]));
            npc.setXRot(head[0]);
        });
    }

    /** A scene that moved the player leaves them where it ended. */
    void placePlayers(Stream<ServerPlayer> viewers) {
        timeline.actor(SceneTimeline.PLAYER, timeline.duration()).ifPresent(end -> {
            V3 w = frame.toWorld(end.pos());
            float yaw = frame.toWorldYaw(end.yaw());
            viewers.forEach(p -> p.teleportTo(p.serverLevel(), w.x(), w.y(), w.z(), yaw, end.pitch()));
        });
    }

    /** Removes actors marked {@code despawnAtEnd}; the others stay as normal NPCs where they stand. */
    void finish(String where) {
        for (SceneDef.ActorBinding b : timeline.definition().actors()) {
            NpcEntity npc = actors.get(b.id());
            if (npc == null || npc.isRemoved()) continue;
            if (b.despawnAtEnd()) npc.discard();
            else {
                npc.releaseFromScene();
                dev.mce.MceServices.get().progress().world().lies(npc, where);
            }
        }
        actors.clear();
    }

    void animate(Optional<String> actor, TrackKey.Anim anim) {
        NpcEntity npc = actor.map(actors::get).orElse(null);
        if (npc != null && !npc.isRemoved()) npc.playAnimation(anim.anim(), anim.loop(), anim.speed());
    }

    int count() {
        return actors.size();
    }
}
