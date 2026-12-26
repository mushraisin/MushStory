package dev.mce.runtime.scene;

import dev.mce.runtime.timeline.AnchorFrame;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Who only watches a scene and who takes part (PROMPT §9, D42). Spectators and the dead see a shared
 * scene as everybody does, but do not answer in it and are not moved. When there is nobody else, they
 * take part: a scene must not wait for an answer that cannot come.
 */
final class Audience {
    /** Players this close to a global scene's anchor watch it together. */
    static final double SHARE_RADIUS = 48;

    private Audience() {}

    static AnchorFrame of(ServerPlayer p) {
        return new AnchorFrame(p.getX(), p.getY(), p.getZ(), 0);
    }

    static boolean near(ServerPlayer p, ServerLevel level, AnchorFrame frame) {
        return p.serverLevel() == level
                && p.distanceToSqr(frame.x(), frame.y(), frame.z()) <= SHARE_RADIUS * SHARE_RADIUS;
    }

    /** Global scenes take everyone near the anchor who is free (D15). */
    static Collection<ServerPlayer> around(
            Collection<ServerPlayer> viewers, ServerLevel level, AnchorFrame frame, Predicate<ServerPlayer> free) {
        Set<ServerPlayer> all = new LinkedHashSet<>(viewers);
        // the dead leave the list of the level a second after they die
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers())
            if (free.test(p) && near(p, level, frame)) all.add(p);
        return all;
    }

    /** Those the story happens to: the dead too, their variables go on. */
    static List<ServerPlayer> players(Stream<ServerPlayer> watching) {
        return those(watching, p -> !p.isSpectator());
    }

    /** Those who can answer, talk and be put somewhere. */
    static List<ServerPlayer> acting(Stream<ServerPlayer> watching) {
        return those(watching, p -> !p.isSpectator() && p.isAlive());
    }

    private static List<ServerPlayer> those(Stream<ServerPlayer> watching, Predicate<ServerPlayer> which) {
        List<ServerPlayer> all = watching.toList(),
                some = all.stream().filter(which).toList();
        return some.isEmpty() ? all : some;
    }

    /** Where the first of them looks from, in the space of the scene. */
    static java.util.Optional<dev.mce.data.model.V3> eye(java.util.stream.Stream<ServerPlayer> all, SceneInstance s) {
        return all.findFirst()
                .map(p -> s.frame.toLocal(new dev.mce.data.model.V3(p.getX(), p.getEyeY(), p.getZ())));
    }
}
