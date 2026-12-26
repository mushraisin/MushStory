package dev.mce.runtime.scene;

import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.SceneDef;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Scenes that go on by themselves at their place (D76): lights, a mill that turns, a boat that rocks. A client gets
 * one when it comes near and the story of the player lets it be seen, and runs it by the time of the world.
 */
public final class AlwaysScenes {
    private static final double NEAR = 112, FAR = 136;
    private static final int EVERY = 10;
    /** Their numbers never meet those of scenes that are watched (from 1) or tried in the editor (-1). */
    private static final int FIRST = 1_000_000;

    /** What somebody has got: another definition or place means another one. */
    private record Given(int number, SceneDef def, AnchorFrame frame) {}

    private final Supplier<StoryRegistry> registry;
    private final SceneDirector director;
    private final Map<UUID, Map<ResourceLocation, Given>> given = new HashMap<>();
    private int next = FIRST;
    private int ticks;

    public AlwaysScenes(Supplier<StoryRegistry> registry, SceneDirector director) {
        this.registry = registry;
        this.director = director;
    }

    public void tick(MinecraftServer server) {
        if (++ticks % EVERY != 0) return;
        StoryRegistry r = registry.get();
        Map<ResourceLocation, SceneDef> all = new HashMap<>();
        r.scenes().forEach((id, def) -> {
            if (def.always()) all.put(id, def);
        });
        given.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        if (all.isEmpty() && given.values().stream().allMatch(Map::isEmpty)) return;
        AnchorStore anchors = AnchorStore.get(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Map<ResourceLocation, Given> has = given.computeIfAbsent(p.getUUID(), x -> new HashMap<>());
            has.entrySet().removeIf(e -> {
                Given g = e.getValue();
                boolean stays = all.get(e.getKey()) == g.def && sees(p, g.def, anchors, FAR, g.frame);
                if (!stays) MceNetwork.send(p, new ScenePayloads.Stop(g.number));
                return !stays;
            });
            all.forEach((id, def) -> {
                if (!has.containsKey(id) && sees(p, def, anchors, NEAR, null))
                    has.put(id, give(p, id, def, anchors, r));
            });
        }
    }

    private boolean sees(ServerPlayer p, SceneDef def, AnchorStore anchors, double near, AnchorFrame at) {
        AnchorStore.Anchor a = def.anchor().flatMap(anchors::find).orElse(null);
        if (a == null) {
            def.anchor()
                    .ifPresent(
                            n -> director.once.warn("anchor_missing", "a scene stands at anchor '" + n + "', not set"));
            return false;
        }
        return a.dimension() == p.level().dimension()
                && (at == null || at.equals(a.frame()))
                && p.distanceToSqr(a.x(), a.y(), a.z()) < near * near
                && def.when()
                        .filter(w -> !Evaluator.test(w, director.context(p.getUUID())))
                        .isEmpty();
    }

    private Given give(ServerPlayer p, ResourceLocation id, SceneDef def, AnchorStore anchors, StoryRegistry r) {
        AnchorFrame f = anchors.find(def.anchor().orElseThrow()).orElseThrow().frame();
        Map<String, List<Double>> curves = SceneSender.curves(r, id);
        byte[] json = SceneSender.definition(new SceneTimeline(def, curves, Map.of()), curves, false);
        int number = next++;
        MceNetwork.send(
                p,
                new ScenePayloads.Start(
                        number, id.toString(), json, f.x(), f.y(), f.z(), f.yaw(), 0, 0, false, false, List.of()));
        return new Given(number, def, f);
    }

    /** Somebody comes with an empty hand: after joining or in another world nothing is there yet. */
    public void forget(ServerPlayer p) {
        given.remove(p.getUUID());
    }
}
