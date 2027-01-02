package dev.mce.client.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Action;
import dev.mce.data.model.Loose;
import dev.mce.data.model.Mover;
import dev.mce.runtime.scene.LooseWay;
import dev.mce.runtime.scene.MoverWay;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** A building goes to its stop and back before the eyes of the author who is making it (D279); the world has it all the time. */
final class MoverLook {
    /** Ticks it rests at either end. */
    private static final int RESTS = 16;

    private final SceneThings things;
    private ScenePlayback scene;
    private String shown = "";
    private int age;

    MoverLook(IEventBus bus, ClientAnims anims, StoryLights lights) {
        things = new SceneThings(Map.of(), anims, lights, new Lands(), new Targets());
        bus.addListener(TryPlayEvent.class, e -> {
            if (!e.part().equals("mover")) return;
            if (e.on()) on(e.json());
            else off();
        });
        bus.addListener(ClientTickEvent.Post.class, e -> tick());
        bus.addListener(RenderLevelStageEvent.class, this::render);
    }

    private void on(String json) {
        if (json.equals(shown)) return;
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        MoverWay way;
        switch (Action.CODEC.parse(JsonOps.INSTANCE, o.get("mover")).result().orElse(null)) {
            case Mover m when m.whole() -> {
                JsonArray f = o.getAsJsonArray("frame");
                way = MoverWay.of(m, new AnchorFrame(f.get(0).getAsDouble(), f.get(1).getAsDouble(), f.get(2).getAsDouble(), f.get(3).getAsFloat()), o.get("stop").getAsInt());
            }
            case Loose l -> {
                List<Vec3> places = new ArrayList<>();
                for (var p : o.getAsJsonArray("places")) places.add(new Vec3(p.getAsJsonArray().get(0).getAsDouble(), p.getAsJsonArray().get(1).getAsDouble(), p.getAsJsonArray().get(2).getAsDouble()));
                way = LooseWay.of(l, places, o.get("falls").getAsDouble());
            }
            case null, default -> {
                off();
                return;
            }
        }
        shown = json;
        scene = new ScenePlayback(-2, "mce:mover", new SceneTimeline(way.scene(), Map.of(), Map.of()), way.frame(), 0, false, Map.of(), 0);
        age = 0;
    }

    private void off() {
        shown = "";
        scene = null;
        things.clear();
    }

    private void tick() {
        if (scene == null) return;
        if (Minecraft.getInstance().level == null) {
            off();
            return;
        }
        things.follow(scene);
        age++;
    }

    private void render(RenderLevelStageEvent e) {
        if (scene == null || age == 0 || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        int lasts = scene.timeline.duration(), whole = 2 * (lasts + RESTS);
        double t = (age + partial) % whole;
        double at = t < RESTS ? 0 : t < RESTS + lasts ? t - RESTS : t < whole - lasts ? lasts : whole - t;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        things.render(at, partial, e.getCamera().getPosition(), e.getPoseStack(), buffers);
        buffers.endBatch();
    }
}
