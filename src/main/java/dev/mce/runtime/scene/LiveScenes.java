package dev.mce.runtime.scene;

import dev.mce.data.expr.Evaluator;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Scenes that happen in the open world (D200): everybody around sees the same moment and goes on walking, fighting and
 * talking. Who comes later sees it from where it is now; who watches a scene of their own comes back into it afterwards.
 */
final class LiveScenes {
    private static final int EVERY = 10, OUT = 24;

    private final SceneDirector director;
    private final BiConsumer<SceneInstance, ServerPlayer> show;

    LiveScenes(SceneDirector director, BiConsumer<SceneInstance, ServerPlayer> show) {
        this.director = director;
        this.show = show;
    }

    /** Who comes, who goes. */
    void tick(SceneInstance s, MinecraftServer server) {
        if (s.clock.tick() % EVERY != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean in = s.viewers.contains(p.getUUID()), sees = sees(s, p, in ? OUT : 0);
            if (sees == in) continue;
            if (sees) {
                s.viewers.add(p.getUUID());
                if (s.apart() || director.watching(p.getUUID()).isEmpty()) show.accept(s, p);
            } else {
                s.viewers.remove(p.getUUID());
                MceNetwork.send(p, new ScenePayloads.Stop(s.id));
            }
        }
    }

    boolean sees(SceneInstance s, ServerPlayer p, int more) {
        double reach = s.timeline.definition().reach() + more;
        return p.serverLevel() == s.level
                && p.distanceToSqr(s.frame.x(), p.getY(), s.frame.z()) <= reach * reach
                && s.timeline
                        .definition()
                        .when()
                        .filter(w -> !Evaluator.test(w, director.context(p.getUUID())))
                        .isEmpty();
    }

    /** A scene of their own is over, or they are somebody new for the client: what happens around them goes on. */
    void again(ServerPlayer p) {
        UUID id = p.getUUID();
        if (director.watching(id).isPresent()) return;
        director.running().filter(s -> s.live() && s.viewers.contains(id)).forEach(s -> show.accept(s, p));
    }
}
