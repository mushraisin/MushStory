package dev.mce.runtime.scene;

import dev.mce.data.model.Enums;
import dev.mce.data.model.SceneDef;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Where a scene plays and who sees it. */
final class SceneStart {
    private SceneStart() {}

    /** Where it plays, when no anchor says so. {@code keeper} looks after the land that flies in it. */
    record Ground(ServerLevel level, AnchorFrame frame, CarriedLand.Keeper keeper) {}

    static SceneInstance make(
            SceneDirector director,
            int n,
            ResourceLocation id,
            SceneDef def,
            ServerPlayer origin,
            Collection<ServerPlayer> viewers,
            Ground at,
            Predicate<ServerPlayer> free) {
        Optional<AnchorStore.Anchor> anchor =
                def.anchor().flatMap(a -> AnchorStore.get(origin.server).find(a));
        if (def.anchor().isPresent() && anchor.isEmpty()) {
            director.once.warn(
                    "anchor_missing",
                    "scene " + id + " uses anchor '" + def.anchor().get()
                            + "' which is not set in this world; playing at the player (/mce anchor set)");
        }
        ServerLevel level = at != null ? at.level : anchor.map(a -> origin.server.getLevel(a.dimension())).orElse(origin.serverLevel());
        AnchorFrame frame = at != null ? at.frame : anchor.map(AnchorStore.Anchor::frame)
                .orElseGet(() ->
                        new AnchorFrame(origin.getX(), origin.getY(), origin.getZ(), Math.round(origin.getYRot())));
        if (def.mode() == Enums.SceneMode.GLOBAL) {
            if (Trips.far(origin, level, frame)) // those beside whoever it begins for go there too
                viewers = Audience.around(viewers, origin.serverLevel(), Audience.of(origin), free);
            viewers = Audience.around(viewers, level, frame, free);
        }
        var curves = SceneSender.curves(director.stories(), id);
        SceneTimeline timeline = new SceneTimeline(def, curves, SceneActions.places(def, frame, level, director.once::warn));
        Set<UUID> ids = new LinkedHashSet<>();
        viewers.forEach(v -> ids.add(v.getUUID()));
        SceneInstance made = new SceneInstance(
                n,
                id,
                timeline,
                frame,
                level,
                ids,
                origin.server.overworld().getGameTime() ^ id.hashCode(),
                new WorldState(level, frame, director.once::warn));
        if (at != null) made.land.keeper = at.keeper;
        return made;
    }
}
