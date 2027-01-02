package dev.mce.runtime.scene;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Control;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.ScenePlaces;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Packs a scene for the clients that watch it. */
final class SceneSender {
    private SceneSender() {}

    static void start(SceneInstance s, ServerPlayer p, byte[] json, StoryRegistry r, Acquaintances acquaintances) {
        List<ScenePayloads.Speaker> speakers = new ArrayList<>();
        for (Map.Entry<ResourceLocation, NpcDef> e : r.npcs().entrySet()) {
            if (!speaks(s.timeline.definition(), e.getKey())) continue;
            NpcDef n = e.getValue();
            boolean known = n.unknownName().isEmpty() || acquaintances.knows(p.getUUID(), e.getKey());
            speakers.add(new ScenePayloads.Speaker(
                    e.getKey().toString(),
                    known ? n.name() : n.unknownName().get(),
                    n.nameColor(),
                    NpcService.skin(n)));
        }
        AnchorFrame f = s.frame;
        s.land.send(p);
        MceNetwork.send(
                p,
                new ScenePayloads.Start(
                        s.id,
                        s.sceneId.toString(),
                        json,
                        f.x(),
                        f.y(),
                        f.z(),
                        f.yaw(),
                        s.clock.tick(),
                        s.seed,
                        !s.live(),
                        !s.live() && s.timeline.definition().skippable(),
                        speakers));
        if (s.paused || s.held || s.clock.active().isPresent()) MceNetwork.send(p, clock(s, false, ScenePayloads.Clock.GOING));
    }

    /** @param result how the last control ended, see {@link ScenePayloads.Clock} */
    static ScenePayloads.Clock clock(SceneInstance s, boolean jump, int result) {
        return new ScenePayloads.Clock(
                s.id,
                s.clock.time(),
                (float) s.clock.rate(),
                s.paused,
                s.held,
                jump,
                s.clock.active().orElse(-1),
                s.clock.left(),
                result,
                closed(s));
    }

    /** Which answers of the question that waits now are closed, a bit for each; never all of them (D176). */
    static int closed(SceneInstance s) {
        List<Control.Input> in = s.clock.waits().map(TrackKey.Control::inputs).orElse(List.of());
        if (in.stream().allMatch(i -> i.require().isEmpty()) || s.viewers.isEmpty()) return 0;
        var facts = MceServices.get().scenes().context(s.viewers.iterator().next());
        int out = 0;
        for (int i = 0; i < in.size(); i++)
            if (in.get(i).require().filter(r -> !Evaluator.test(r, facts)).isPresent()) out |= 1 << i;
        return out == (1 << in.size()) - 1 ? 0 : out;
    }

    private static boolean speaks(SceneDef def, ResourceLocation npc) {
        return def.tracks().stream()
                .flatMap(t -> t.keys().stream())
                .anyMatch(k -> k instanceof TrackKey.Subtitle st
                        && st.speaker().filter(npc::equals).isPresent());
    }

    static Map<String, List<Double>> curves(StoryRegistry r, ResourceLocation scene) {
        return r.projects().values().stream()
                .filter(p -> p.id().getNamespace().equals(scene.getNamespace()))
                .findFirst()
                .map(ProjectDef::curves)
                .orElse(Map.of());
    }

    static byte[] definition(SceneTimeline timeline, Map<String, List<Double>> curves, boolean brought) {
        JsonObject o = new JsonObject();
        o.add(
                "scene",
                SceneDef.CODEC
                        .encodeStart(JsonOps.INSTANCE, timeline.definition())
                        .getOrThrow());
        // whoever was only brought there to watch is not in the picture
        if (brought && timeline.definition().others() == dev.mce.data.model.Enums.Others.GHOST)
            o.getAsJsonObject("scene").addProperty("others", "nobody");
        o.add("places", ScenePlaces.write(timeline.places()));
        o.add(
                "curves",
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE.listOf())
                        .encodeStart(JsonOps.INSTANCE, curves)
                        .getOrThrow());
        return ScenePayloads.gzip(o.toString());
    }
}
